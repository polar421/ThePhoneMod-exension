package dev.thephonemod.ffmpeg;

import static org.bytedeco.ffmpeg.global.avcodec.*;
import static org.bytedeco.ffmpeg.global.avformat.*;
import static org.bytedeco.ffmpeg.global.avutil.*;

import dev.thephonemod.video.codec.VideoKit;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Path;
import org.bytedeco.ffmpeg.avcodec.AVPacket;
import org.bytedeco.ffmpeg.avformat.AVFormatContext;
import org.bytedeco.ffmpeg.avformat.AVStream;
import org.bytedeco.ffmpeg.avutil.AVDictionary;
import org.bytedeco.ffmpeg.avutil.AVRational;
import org.bytedeco.javacpp.BytePointer;
import org.bytedeco.javacpp.IntPointer;

final class Mp4Writer implements VideoKit.Movie {
    private final H264 encoder;
    private final AVFormatContext out = new AVFormatContext(null);
    private final AVStream stream;
    private final AVRational step;
    private final int w;
    private final int h;
    private IntPointer room;
    private long last = -1L;
    private boolean started;
    private boolean closed;

    Mp4Writer(Path to, H264 encoder, int w, int h, int fps) throws IOException {
        this.encoder = encoder;
        this.w = w;
        this.h = h;
        this.step = av_make_q(1, fps);
        try {
            FfKit.check(avformat_alloc_output_context2(this.out, null, "mp4", to.toString()), "make the file");
            this.stream = avformat_new_stream(this.out, null);
            FfKit.check(avcodec_parameters_from_context(this.stream.codecpar(), encoder.codec), "describe the video");
            this.stream.time_base(av_make_q(1, fps * 512));
            this.stream.avg_frame_rate(av_make_q(fps, 1));
            this.stream.r_frame_rate(av_make_q(fps, 1));
            FfKit.openFile(this.out, to);
            FfKit.check(avformat_write_header(this.out, (AVDictionary)null), "start the file");
            this.started = true;
        } catch (IOException e) {
            this.close();
            throw e;
        }
    }

    @Override
    public synchronized void add(ByteBuffer rgba, int w, int h, boolean flipped, long frame) throws IOException {
        this.add(new BytePointer(rgba), w, h, AV_PIX_FMT_RGBA, flipped, frame);
    }

    @Override
    public synchronized void add(int[] argb, long frame) throws IOException {
        if (this.room == null) {
            this.room = new IntPointer((long)this.w * this.h + VideoKit.SPARE);
        }

        this.room.put(argb, 0, this.w * this.h);
        this.add(new BytePointer(this.room), this.w, this.h, AV_PIX_FMT_BGRA, false, frame);
    }

    private void add(BytePointer px, int w, int h, int format, boolean flipped, long frame) throws IOException {
        if (!this.closed && frame > this.last) {
            this.last = frame;
            this.encoder.send(px, w, h, format, flipped, false, frame);
            this.write();
        }
    }

    private void write() throws IOException {
        AVPacket p = this.encoder.packet;
        while (avcodec_receive_packet(this.encoder.codec, p) >= 0) {
            av_packet_rescale_ts(p, this.step, this.stream.time_base());
            p.stream_index(0);
            p.duration(av_rescale_q(1L, this.step, this.stream.time_base()));
            FfKit.check(av_interleaved_write_frame(this.out, p), "write the video");
            av_packet_unref(p);
        }
    }

    @Override
    public synchronized void finish() throws IOException {
        if (!this.closed) {
            avcodec_send_frame(this.encoder.codec, null);
            this.write();
            FfKit.check(av_write_trailer(this.out), "finish the file");
            this.close();
        }
    }

    @Override
    public synchronized void close() {
        if (!this.closed) {
            this.closed = true;
            this.encoder.close();
            FfKit.closeFile(this.out);
            if (this.room != null) {
                this.room.close();
            }
        }
    }
}
