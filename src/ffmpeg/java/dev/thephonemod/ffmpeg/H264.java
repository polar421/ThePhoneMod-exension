package dev.thephonemod.ffmpeg;

import static org.bytedeco.ffmpeg.global.avcodec.*;
import static org.bytedeco.ffmpeg.global.avutil.*;

import dev.thephonemod.video.codec.VideoKit;
import java.io.IOException;
import java.nio.ByteBuffer;
import org.bytedeco.ffmpeg.avcodec.AVCodec;
import org.bytedeco.ffmpeg.avcodec.AVCodecContext;
import org.bytedeco.ffmpeg.avcodec.AVPacket;
import org.bytedeco.ffmpeg.avutil.AVDictionary;
import org.bytedeco.ffmpeg.avutil.AVFrame;
import org.bytedeco.javacpp.BytePointer;
import org.bytedeco.javacpp.Pointer;

final class H264 implements VideoKit.Encoder {
    final AVCodecContext codec;
    final AVPacket packet;
    private final AVFrame frame;
    private final Convert convert = new Convert();
    private final boolean direct;
    private long count;
    private boolean closed;

    H264(String name, int w, int h, int fps, long bits, boolean live) throws IOException {
        AVCodec c = avcodec_find_encoder_by_name(name);
        if (c == null) {
            throw new IOException(name + " isn't here");
        }

        boolean nvidia = name.equals("h264_nvenc");
        boolean soft = name.equals("libopenh264");
        int format = nvidia ? AV_PIX_FMT_RGB0 : soft ? AV_PIX_FMT_YUV420P : AV_PIX_FMT_NV12;
        AVCodecContext x = avcodec_alloc_context3(c);
        x.width(w).height(h).pix_fmt(format).bit_rate(bits).max_b_frames(0);
        x.time_base(av_make_q(1, fps)).framerate(av_make_q(fps, 1));
        x.gop_size(live ? fps * 10 : Math.max(1, fps / 2));
        x.color_range(AVCOL_RANGE_MPEG).colorspace(AVCOL_SPC_SMPTE170M).color_primaries(AVCOL_PRI_BT709).color_trc(AVCOL_TRC_BT709);
        AVDictionary o = new AVDictionary(null);
        if (live) {
            x.flags(x.flags() | AV_CODEC_FLAG_LOW_DELAY);
            x.rc_max_rate(bits);
            x.rc_buffer_size((int)Math.min(3_000_000L, bits / 5L));
            if (h > 1300) {
                x.slices(4);
            }
        }

        if (nvidia) {
            set(o, "preset", live && h > 2000 ? "p3" : live ? "p5" : "p4");
            set(o, "spatial-aq", "1");
            set(o, "tune", live ? "ull" : "hq");
            set(o, "rc", live ? "cbr" : "vbr");
            set(o, "zerolatency", "1");
            set(o, "delay", "0");
            set(o, "forced-idr", "1");
            if (!live) {
                x.rc_max_rate(bits * 2L);
            }
        } else if (soft) {
            x.thread_count(Math.max(1, Math.min(8, Runtime.getRuntime().availableProcessors() - 2)));
            x.slices(x.thread_count());
            set(o, "rc_mode", "bitrate");
            set(o, "allow_skip_frames", "0");
        } else if (name.equals("h264_mf")) {
            set(o, "hw_encoding", "1");
            set(o, "rate_control", live ? "ld_vbr" : "u_vbr");
            set(o, "scenario", live ? "video_conference" : "archive");
        } else if (name.equals("h264_videotoolbox")) {
            set(o, "realtime", "1");
            set(o, "allow_sw", "0");
        } else if (name.equals("h264_amf")) {
            set(o, "usage", live ? "ultralowlatency" : "transcoding");
        }

        int opened = avcodec_open2(x, c, o);
        av_dict_free(o);
        if (opened < 0) {
            avcodec_free_context(x);
            FfKit.check(opened, "start " + name);
        }

        this.codec = x;
        this.direct = nvidia;
        this.packet = av_packet_alloc();
        this.frame = av_frame_alloc();
        this.frame.format(format).width(w).height(h);
        this.frame.color_range(AVCOL_RANGE_MPEG).colorspace(AVCOL_SPC_SMPTE170M);
        FfKit.check(av_frame_get_buffer(this.frame, 0), "make room for a picture");
    }

    private static void set(AVDictionary o, String key, String value) {
        av_dict_set(o, key, value, 0);
    }

    void send(BytePointer px, int w, int h, int format, boolean flipped, boolean key, long at) throws IOException {
        FfKit.check(av_frame_make_writable(this.frame), "make room for a picture");
        if (this.direct && w == this.codec.width() && h == this.codec.height() && format == AV_PIX_FMT_RGBA) {
            BytePointer to = this.frame.data(0);
            int line = this.frame.linesize(0);
            long wide = w * 4L;
            for (int y = 0; y < h; y++) {
                long row = flipped ? h - 1 - y : y;
                Pointer.memcpy(new BytePointer(to).position((long)y * line), new BytePointer(px).position(px.position() + row * wide), wide);
            }
        } else {
            this.convert.toFrame(px, w, h, format, flipped, this.frame);
        }

        this.frame.pts(at);
        this.frame.pict_type(key ? AV_PICTURE_TYPE_I : AV_PICTURE_TYPE_NONE);
        FfKit.check(avcodec_send_frame(this.codec, this.frame), "encode a picture");
    }

    @Override
    public synchronized byte[] encode(ByteBuffer rgba, int w, int h, boolean flipped, boolean key) throws IOException {
        if (this.closed) {
            return null;
        }

        this.send(new BytePointer(rgba), w, h, AV_PIX_FMT_RGBA, flipped, key || this.count == 0L, this.count++);
        byte[] out = null;
        while (avcodec_receive_packet(this.codec, this.packet) >= 0) {
            byte[] b = new byte[this.packet.size()];
            this.packet.data().get(b);
            av_packet_unref(this.packet);
            if (out == null) {
                out = b;
            } else {
                byte[] both = java.util.Arrays.copyOf(out, out.length + b.length);
                System.arraycopy(b, 0, both, out.length, b.length);
                out = both;
            }
        }

        return out;
    }

    @Override
    public synchronized void close() {
        if (!this.closed) {
            this.closed = true;
            avcodec_free_context(this.codec);
            av_packet_free(this.packet);
            av_frame_free(this.frame);
            this.convert.close();
        }
    }
}
