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

final class H264Reader implements VideoKit.Decoder {
    private static final int MOST = 4096;
    private static final int SPARE = VideoKit.SPARE;
    private final AVCodecContext codec;
    private final AVPacket packet = av_packet_alloc();
    private final AVFrame frame = av_frame_alloc();
    private final AVFrame fresh = av_frame_alloc();
    private final Convert convert = new Convert();
    private boolean closed;

    H264Reader() throws IOException {
        AVCodec c = avcodec_find_decoder(AV_CODEC_ID_H264);
        this.codec = avcodec_alloc_context3(c);
        this.codec.thread_count(4).thread_type(AVCodecContext.FF_THREAD_SLICE);
        this.codec.flags(this.codec.flags() | AV_CODEC_FLAG_LOW_DELAY);
        this.codec.max_pixels((long)MOST * MOST);
        FfKit.check(avcodec_open2(this.codec, c, (AVDictionary)null), "start the decoder");
    }

    @Override
    public synchronized boolean decode(byte[] data) {
        if (this.closed || av_new_packet(this.packet, data.length) < 0) {
            return false;
        }

        this.packet.data().put(data);
        int sent = avcodec_send_packet(this.codec, this.packet);
        av_packet_unref(this.packet);
        boolean got = false;
        while (sent >= 0 && avcodec_receive_frame(this.codec, this.fresh) >= 0) {
            av_frame_unref(this.frame);
            av_frame_move_ref(this.frame, this.fresh);
            got = true;
        }

        return got && this.frame.decode_error_flags() == 0;
    }

    @Override
    public int width() {
        return this.frame.width();
    }

    @Override
    public int height() {
        return this.frame.height();
    }

    @Override
    public synchronized void picture(ByteBuffer rgba, int w, int h) {
        if (!this.closed && this.width() > 0 && rgba.capacity() >= w * h * 4L + SPARE) {
            try {
                this.convert.toPixels(this.frame, new BytePointer(rgba), w, h, AV_PIX_FMT_RGBA);
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    @Override
    public synchronized void close() {
        if (!this.closed) {
            this.closed = true;
            avcodec_free_context(this.codec);
            av_packet_free(this.packet);
            av_frame_free(this.frame);
            av_frame_free(this.fresh);
            this.convert.close();
        }
    }
}
