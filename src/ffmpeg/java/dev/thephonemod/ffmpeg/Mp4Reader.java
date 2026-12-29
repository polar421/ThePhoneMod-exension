package dev.thephonemod.ffmpeg;

import static org.bytedeco.ffmpeg.global.avcodec.*;
import static org.bytedeco.ffmpeg.global.avformat.*;
import static org.bytedeco.ffmpeg.global.avutil.*;
import static org.bytedeco.ffmpeg.global.swresample.*;

import dev.thephonemod.video.codec.VideoKit;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Arrays;
import org.bytedeco.ffmpeg.avcodec.AVCodec;
import org.bytedeco.ffmpeg.avcodec.AVCodecContext;
import org.bytedeco.ffmpeg.avcodec.AVPacket;
import org.bytedeco.ffmpeg.avformat.AVFormatContext;
import org.bytedeco.ffmpeg.avformat.AVStream;
import org.bytedeco.ffmpeg.avutil.AVChannelLayout;
import org.bytedeco.ffmpeg.avutil.AVDictionary;
import org.bytedeco.ffmpeg.avutil.AVFrame;
import org.bytedeco.ffmpeg.swresample.SwrContext;
import org.bytedeco.javacpp.BytePointer;
import org.bytedeco.javacpp.PointerPointer;
import org.bytedeco.javacpp.ShortPointer;

final class Mp4Reader implements VideoKit.Film {
    private static final long KEEP_BYTES = 320_000_000L;
    private final Path path;
    private final AVFormatContext in = new AVFormatContext(null);
    private final AVStream stream;
    private final AVCodecContext codec;
    private final AVPacket packet = av_packet_alloc();
    private final Convert convert = new Convert();
    private final ArrayDeque<AVFrame> behind = new ArrayDeque<>();
    private final int index;
    private final int fps;
    private final int frames;
    private final double tick;
    private final long first;
    private AVFrame now;
    private AVFrame next;
    private boolean ended;
    private boolean closed;

    Mp4Reader(Path path) throws IOException {
        this.path = path;
        FfKit.check(avformat_open_input(this.in, path.toString(), null, null), "open the video");
        FfKit.check(avformat_find_stream_info(this.in, (AVDictionary)null), "read the video");
        AVCodec c = new AVCodec(null);
        this.index = FfKit.check(av_find_best_stream(this.in, AVMEDIA_TYPE_VIDEO, -1, -1, c, 0), "find the picture");
        this.stream = this.in.streams(this.index);
        this.codec = avcodec_alloc_context3(c);
        FfKit.check(avcodec_parameters_to_context(this.codec, this.stream.codecpar()), "read the video");
        this.codec.thread_count(Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() / 2)));
        FfKit.check(avcodec_open2(this.codec, c, (AVDictionary)null), "start the decoder");
        double rate = av_q2d(this.stream.r_frame_rate());
        if (!(rate >= 5.0 && rate <= 121.0)) {
            rate = av_q2d(this.stream.avg_frame_rate());
        }

        this.fps = (int)Math.max(1L, Math.min(60L, Math.round(Double.isFinite(rate) ? rate : 30.0)));
        this.tick = av_q2d(this.stream.time_base());
        this.first = this.stream.start_time() == AV_NOPTS_VALUE ? 0L : this.stream.start_time();
        double secs = this.stream.duration() == AV_NOPTS_VALUE ? this.in.duration() / (double)AV_TIME_BASE : this.stream.duration() * this.tick;
        this.frames = (int)Math.max(1L, Math.min(10_000_000L, Math.round(secs * this.fps)));
    }

    @Override
    public int width() {
        return this.codec.width();
    }

    @Override
    public int height() {
        return this.codec.height();
    }

    @Override
    public int fps() {
        return this.fps;
    }

    @Override
    public int frames() {
        return this.frames;
    }

    private int place(AVFrame f) {
        long t = f.best_effort_timestamp() == AV_NOPTS_VALUE ? f.pts() : f.best_effort_timestamp();
        return (int)Math.round((t - this.first) * this.tick * this.fps);
    }

    private AVFrame decode() {
        AVFrame f = av_frame_alloc();
        while (true) {
            int got = avcodec_receive_frame(this.codec, f);
            if (got >= 0) {
                return f;
            }

            if (got != AVERROR_EAGAIN() || this.ended) {
                av_frame_free(f);
                return null;
            }

            int read;
            while ((read = av_read_frame(this.in, this.packet)) >= 0 && this.packet.stream_index() != this.index) {
                av_packet_unref(this.packet);
            }

            if (read < 0) {
                this.ended = true;
                avcodec_send_packet(this.codec, null);
            } else {
                avcodec_send_packet(this.codec, this.packet);
                av_packet_unref(this.packet);
            }
        }
    }

    private void seek(int frame) {
        long t = this.first + Math.round(frame / (double)this.fps / this.tick);
        av_seek_frame(this.in, this.index, t, AVSEEK_FLAG_BACKWARD);
        avcodec_flush_buffers(this.codec);
        this.ended = false;
        this.drop();
        this.now = this.decode();
        this.next = this.now == null ? null : this.decode();
    }

    private void drop() {
        if (this.now != null) {
            av_frame_free(this.now);
        }

        if (this.next != null) {
            av_frame_free(this.next);
        }

        this.now = this.next = null;
    }

    private void forget() {
        for (AVFrame f : this.behind) {
            av_frame_free(f);
        }

        this.behind.clear();
    }

    private AVFrame find(int frame) {
        if (this.now != null && this.place(this.now) > frame) {
            AVFrame kept = null;
            for (AVFrame f : this.behind) {
                if (this.place(f) <= frame) {
                    kept = f;
                }
            }

            if (kept != null) {
                return kept;
            }

            this.forget();
            this.seek(frame);
            long each = this.codec.width() * (long)this.codec.height() * 3L / 2L;
            while (this.next != null && this.place(this.next) <= frame) {
                if ((this.behind.size() + 1) * each < KEEP_BYTES) {
                    this.behind.addLast(this.now);
                } else {
                    av_frame_free(this.now);
                }

                this.now = this.next;
                this.next = this.decode();
            }

            return this.now;
        }

        if (this.now == null || this.next != null && frame - this.place(this.next) > this.fps * 2) {
            this.seek(frame);
        }

        if (!this.behind.isEmpty() && this.next != null && this.place(this.next) <= frame) {
            this.forget();
        }

        while (this.next != null && this.place(this.next) <= frame) {
            av_frame_free(this.now);
            this.now = this.next;
            this.next = this.decode();
        }

        return this.now;
    }

    @Override
    public synchronized void read(int frame, ByteBuffer rgba, int w, int h) throws IOException {
        if (this.closed) {
            throw new IOException("closed");
        }

        AVFrame f = this.find(Math.max(0, Math.min(this.frames - 1, frame)));
        if (f == null) {
            throw new IOException("no picture there");
        }

        if (rgba.capacity() < w * h * 4L + VideoKit.SPARE) {
            throw new IOException("too little room");
        }

        this.convert.toPixels(f, new BytePointer(rgba), w, h, AV_PIX_FMT_RGBA);
    }

    @Override
    public short[] sound(int maxSeconds) throws IOException {
        AVFormatContext a = new AVFormatContext(null);
        AVCodecContext x = null;
        AVPacket p = av_packet_alloc();
        AVFrame f = av_frame_alloc();
        SwrContext swr = new SwrContext(null);
        AVChannelLayout mono = new AVChannelLayout();
        try {
            FfKit.check(avformat_open_input(a, this.path.toString(), null, null), "open the video");
            FfKit.check(avformat_find_stream_info(a, (AVDictionary)null), "read the video");
            AVCodec c = new AVCodec(null);
            int at = av_find_best_stream(a, AVMEDIA_TYPE_AUDIO, -1, -1, c, 0);
            if (at < 0) {
                return null;
            }

            x = avcodec_alloc_context3(c);
            avcodec_parameters_to_context(x, a.streams(at).codecpar());
            FfKit.check(avcodec_open2(x, c, (AVDictionary)null), "read the sound");
            av_channel_layout_default(mono, 1);
            FfKit.check(swr_alloc_set_opts2(swr, mono, AV_SAMPLE_FMT_S16, 48000, x.ch_layout(), x.sample_fmt(), x.sample_rate(), 0, null), "read the sound");
            FfKit.check(swr_init(swr), "read the sound");
            int most = maxSeconds * 48000;
            short[] pcm = new short[Math.min(most, (int)Math.min(Integer.MAX_VALUE, a.duration() / 1_000_000.0 * 48000.0 + 9600.0))];
            int n = 0;
            while (n < pcm.length && av_read_frame(a, p) >= 0) {
                if (p.stream_index() == at) {
                    avcodec_send_packet(x, p);
                    while (n < pcm.length && avcodec_receive_frame(x, f) >= 0) {
                        int room = (int)(f.nb_samples() * 48000L / x.sample_rate()) + 256;
                        try (ShortPointer out = new ShortPointer((long)room); PointerPointer<ShortPointer> to = new PointerPointer<>(1L)) {
                            to.put(0L, out);
                            int got = swr_convert(swr, to, room, f.extended_data(), f.nb_samples());
                            if (got > 0) {
                                int take = Math.min(got, pcm.length - n);
                                out.get(pcm, n, take);
                                n += take;
                            }
                        }
                    }
                }

                av_packet_unref(p);
            }

            return n == 0 ? null : Arrays.copyOf(pcm, n);
        } finally {
            swr_free(swr);
            av_packet_free(p);
            av_frame_free(f);
            mono.close();
            if (x != null) {
                avcodec_free_context(x);
            }

            if (!a.isNull()) {
                avformat_close_input(a);
            }
        }
    }

    @Override
    public synchronized void close() {
        if (!this.closed) {
            this.closed = true;
            this.drop();
            this.forget();
            av_packet_free(this.packet);
            avcodec_free_context(this.codec);
            avformat_close_input(this.in);
            this.convert.close();
        }
    }
}
