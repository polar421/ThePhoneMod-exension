package dev.thephonemod.ffmpeg;

import static org.bytedeco.ffmpeg.global.avcodec.*;
import static org.bytedeco.ffmpeg.global.avformat.*;
import static org.bytedeco.ffmpeg.global.avutil.*;

import dev.thephonemod.video.codec.VideoKit;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Path;
import org.bytedeco.ffmpeg.avcodec.AVCodec;
import org.bytedeco.ffmpeg.avcodec.AVCodecContext;
import org.bytedeco.ffmpeg.avcodec.AVPacket;
import org.bytedeco.ffmpeg.avformat.AVFormatContext;
import org.bytedeco.ffmpeg.avformat.AVIOContext;
import org.bytedeco.ffmpeg.avformat.AVStream;
import org.bytedeco.ffmpeg.avutil.AVDictionary;
import org.bytedeco.ffmpeg.avutil.AVFrame;
import org.bytedeco.javacpp.BytePointer;
import org.bytedeco.javacpp.FloatPointer;

public final class FfKit implements VideoKit {
    private static final String SOFTWARE = "libopenh264";
    private final String best;

    public FfKit(boolean careful) throws IOException {
        av_log_set_level(AV_LOG_FATAL);
        this.best = pick(careful);
    }

    private static String pick(boolean careful) throws IOException {
        String os = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
        String[] tries = os.contains("win") ? new String[]{"h264_nvenc", "h264_amf", "h264_mf"} : os.contains("mac") ? new String[]{"h264_videotoolbox"} : new String[]{"h264_nvenc"};
        for (String name : tries) {
            if (!careful && works(name)) {
                return name;
            }
        }

        if (works(SOFTWARE)) {
            return SOFTWARE;
        }

        throw new IOException("no way to make H.264 video here");
    }

    private static boolean works(String name) {
        ByteBuffer grey = ByteBuffer.allocateDirect(360 * 640 * 4);
        try (H264 e = new H264(name, 360, 640, 30, 1_000_000L, true)) {
            for (int i = 0; i < 3; i++) {
                if (e.encode(grey, 360, 640, false, i == 0) != null) {
                    return true;
                }
            }
        } catch (IOException e) {
            return false;
        }

        return false;
    }

    @Override
    public String encoderName() {
        return this.best;
    }

    @Override
    public boolean hardware() {
        return !this.best.equals(SOFTWARE);
    }

    private H264 make(int w, int h, int fps, long bits, boolean live) throws IOException {
        try {
            return new H264(this.best, w, h, fps, bits, live);
        } catch (IOException e) {
            if (!this.hardware()) {
                throw e;
            }

            return new H264(SOFTWARE, w, h, fps, bits, live);
        }
    }

    @Override
    public Encoder encoder(int w, int h, int fps, long bits) throws IOException {
        return this.make(w, h, fps, bits, true);
    }

    @Override
    public Decoder decoder() throws IOException {
        return new H264Reader();
    }

    @Override
    public Shrinker shrinker() {
        Convert c = new Convert();
        return new Shrinker() {
            @Override
            public void shrink(ByteBuffer rgba, int w, int h, boolean flipped, ByteBuffer to, int tw, int th) throws IOException {
                if (to.capacity() < tw * th * 4L + SPARE) {
                    throw new IOException("too little room");
                }

                c.toPixels(new BytePointer(rgba), w, h, flipped, new BytePointer(to), tw, th);
            }

            @Override
            public void close() {
                c.close();
            }
        };
    }

    @Override
    public Movie movie(Path to, int w, int h, int fps, long bits) throws IOException {
        return new Mp4Writer(to, this.make(w, h, fps, bits, false), w, h, fps);
    }

    @Override
    public Film open(Path from) throws IOException {
        return new Mp4Reader(from);
    }

    @Override
    public void addSound(Path picture, short[] pcm, Path to) throws IOException {
        AVFormatContext in = new AVFormatContext(null);
        AVFormatContext out = new AVFormatContext(null);
        AVPacket p = av_packet_alloc();
        AVCodecContext aac = null;
        AVFrame tone = null;
        try {
            check(avformat_open_input(in, picture.toString(), null, null), "open the recording");
            check(avformat_find_stream_info(in, (AVDictionary)null), "read the recording");
            int v = check(av_find_best_stream(in, AVMEDIA_TYPE_VIDEO, -1, -1, (AVCodec)null, 0), "find the picture");
            check(avformat_alloc_output_context2(out, null, "mp4", to.toString()), "make the file");
            AVStream from = in.streams(v);
            AVStream vs = avformat_new_stream(out, null);
            check(avcodec_parameters_copy(vs.codecpar(), from.codecpar()), "copy the picture");
            vs.codecpar().codec_tag(0);
            vs.time_base(from.time_base());
            vs.avg_frame_rate(from.avg_frame_rate());
            vs.r_frame_rate(from.r_frame_rate());
            AVStream as = null;
            if (pcm != null && pcm.length > 0) {
                AVCodec c = avcodec_find_encoder(AV_CODEC_ID_AAC);
                aac = avcodec_alloc_context3(c);
                aac.sample_fmt(AV_SAMPLE_FMT_FLTP).sample_rate(48000).bit_rate(128000L);
                av_channel_layout_default(aac.ch_layout(), 1);
                aac.time_base(av_make_q(1, 48000));
                aac.flags(aac.flags() | AV_CODEC_FLAG_GLOBAL_HEADER);
                check(avcodec_open2(aac, c, (AVDictionary)null), "start the sound");
                as = avformat_new_stream(out, null);
                check(avcodec_parameters_from_context(as.codecpar(), aac), "add the sound");
                as.time_base(av_make_q(1, 48000));
                tone = av_frame_alloc();
                tone.nb_samples(aac.frame_size()).format(AV_SAMPLE_FMT_FLTP).sample_rate(48000);
                av_channel_layout_default(tone.ch_layout(), 1);
                check(av_frame_get_buffer(tone, 0), "make room for the sound");
            }

            openFile(out, to);
            AVDictionary how = new AVDictionary(null);
            av_dict_set(how, "movflags", "+faststart", 0);
            int began = avformat_write_header(out, how);
            av_dict_free(how);
            check(began, "start the file");
            int at = 0;
            while (av_read_frame(in, p) >= 0) {
                if (p.stream_index() == v) {
                    double t = p.pts() * av_q2d(from.time_base());
                    while (as != null && at < pcm.length && at / 48000.0 <= t) {
                        at = sound(aac, tone, pcm, at, out, as);
                    }

                    av_packet_rescale_ts(p, from.time_base(), vs.time_base());
                    p.stream_index(vs.index());
                    p.pos(-1L);
                    check(av_interleaved_write_frame(out, p), "write the picture");
                }

                av_packet_unref(p);
            }

            while (as != null && at < pcm.length) {
                at = sound(aac, tone, pcm, at, out, as);
            }

            if (as != null) {
                avcodec_send_frame(aac, null);
                drain(aac, out, as);
            }

            check(av_write_trailer(out), "finish the file");
        } finally {
            av_packet_free(p);
            if (tone != null) {
                av_frame_free(tone);
            }

            if (aac != null) {
                avcodec_free_context(aac);
            }

            if (!in.isNull()) {
                avformat_close_input(in);
            }

            closeFile(out);
        }
    }

    private static int sound(AVCodecContext aac, AVFrame f, short[] pcm, int at, AVFormatContext out, AVStream to) throws IOException {
        check(av_frame_make_writable(f), "make room for the sound");
        int size = aac.frame_size();
        FloatPointer d = new FloatPointer(f.data(0)).capacity(size);
        float[] part = new float[size];
        for (int i = 0; i < size && at + i < pcm.length; i++) {
            part[i] = pcm[at + i] / 32768.0F;
        }

        d.put(part, 0, size);
        f.pts(at);
        check(avcodec_send_frame(aac, f), "encode the sound");
        drain(aac, out, to);
        return at + size;
    }

    private static void drain(AVCodecContext aac, AVFormatContext out, AVStream to) throws IOException {
        AVPacket p = av_packet_alloc();
        try {
            while (avcodec_receive_packet(aac, p) >= 0) {
                av_packet_rescale_ts(p, aac.time_base(), to.time_base());
                p.stream_index(to.index());
                check(av_interleaved_write_frame(out, p), "write the sound");
                av_packet_unref(p);
            }
        } finally {
            av_packet_free(p);
        }
    }

    static void openFile(AVFormatContext out, Path to) throws IOException {
        AVIOContext io = new AVIOContext(null);
        check(avio_open(io, to.toString(), AVIO_FLAG_WRITE), "write the file");
        out.pb(io);
    }

    static void closeFile(AVFormatContext out) {
        if (!out.isNull()) {
            if (out.pb() != null) {
                avio_closep(out.pb());
                out.pb(null);
            }

            avformat_free_context(out);
        }
    }

    static int check(int result, String what) throws IOException {
        if (result < 0) {
            BytePointer why = new BytePointer(256L);
            av_strerror(result, why, 256L);
            String s = why.getString();
            why.close();
            throw new IOException("couldn't " + what + ": " + s);
        }

        return result;
    }
}
