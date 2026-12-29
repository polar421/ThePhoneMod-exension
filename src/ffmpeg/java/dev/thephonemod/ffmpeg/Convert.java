package dev.thephonemod.ffmpeg;

import static org.bytedeco.ffmpeg.global.avutil.*;
import static org.bytedeco.ffmpeg.global.swscale.*;

import java.io.IOException;
import java.util.stream.IntStream;
import org.bytedeco.ffmpeg.avutil.AVFrame;
import org.bytedeco.ffmpeg.swscale.SwsContext;
import org.bytedeco.javacpp.BytePointer;
import org.bytedeco.javacpp.IntPointer;
import org.bytedeco.javacpp.Pointer;
import org.bytedeco.javacpp.PointerPointer;

final class Convert implements AutoCloseable {
    private static final int ONE = 1 << 16;
    private SwsContext[] parts = new SwsContext[0];
    private int sw;
    private int sh;
    private int sf;
    private int dw;
    private int dh;
    private int df;
    private int space = -2;

    private void ready(int sw, int sh, int sf, int dw, int dh, int df, int space, boolean full) throws IOException {
        int key = space * 2 + (full ? 1 : 0);
        if (this.parts.length > 0 && sw == this.sw && sh == this.sh && sf == this.sf && dw == this.dw && dh == this.dh && df == this.df && key == this.space) {
            return;
        }

        this.close();
        boolean same = sw == dw && sh == dh;
        int n = same && sh >= 1440 && sh % 16 == 0 && sw % 16 == 0 ? Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() / 2)) : 1;
        n = n == 3 ? 2 : n;
        SwsContext[] made = new SwsContext[n];
        for (int i = 0; i < n; i++) {
            made[i] = sws_getContext(sw, sh / n, sf, dw, dh / n, df, same ? SWS_POINT : dw * 2 <= sw ? SWS_AREA : SWS_BILINEAR, null, null, (double[])null);
            if (made[i] == null) {
                throw new IOException("can't convert this picture");
            }

            IntPointer from = sws_getCoefficients(space == AVCOL_SPC_BT709 ? SWS_CS_ITU709 : SWS_CS_ITU601);
            sws_setColorspaceDetails(made[i], from, full ? 1 : 0, sws_getCoefficients(SWS_CS_ITU601), 0, 0, ONE, ONE);
        }

        this.parts = made;
        this.sw = sw;
        this.sh = sh;
        this.sf = sf;
        this.dw = dw;
        this.dh = dh;
        this.df = df;
        this.space = key;
    }

    void toFrame(BytePointer px, int w, int h, int format, boolean flipped, AVFrame out) throws IOException {
        this.ready(w, h, format, out.width(), out.height(), out.format(), AVCOL_SPC_SMPTE170M, true);
        int n = this.parts.length;
        int high = h / n;
        this.each(i -> {
            int first = flipped ? h - 1 - i * high : i * high;
            BytePointer row = new BytePointer(px).position(px.position() + (long)first * w * 4L);
            boolean two = out.format() == AV_PIX_FMT_NV12;
            boolean packed = out.data(1) == null;
            PointerPointer<BytePointer> to = new PointerPointer<>(4L);
            to.put(0L, at(out, 0, (long)i * high));
            to.put(1L, packed ? null : at(out, 1, (long)i * high / 2));
            to.put(2L, packed || two ? null : at(out, 2, (long)i * high / 2));
            to.put(3L, (Pointer)null);
            run(this.parts[i], row, flipped ? -w * 4 : w * 4, high, to, out.linesize());
        });
    }

    private static BytePointer at(AVFrame f, int plane, long row) {
        BytePointer p = f.data(plane);
        return new BytePointer(p).position(p.position() + row * f.linesize(plane));
    }

    private static void run(SwsContext c, BytePointer row, int stride, int high, PointerPointer<BytePointer> to, IntPointer lines) {
        try (PointerPointer<BytePointer> from = new PointerPointer<>(4L); IntPointer step = new IntPointer(4L)) {
            from.put(0L, row);
            for (int k = 1; k < 4; k++) {
                from.put(k, (Pointer)null);
                step.put(k, 0);
            }

            step.put(0L, stride);
            sws_scale(c, from, step, 0, high, to, lines);
        }

        to.close();
    }

    void toPixels(AVFrame f, BytePointer px, int w, int h, int format) throws IOException {
        this.ready(f.width(), f.height(), f.format(), w, h, format, f.colorspace(), f.color_range() == AVCOL_RANGE_JPEG);
        int n = this.parts.length;
        int high = f.height() / n;
        this.each(i -> {
            try (PointerPointer<BytePointer> from = new PointerPointer<>(4L); PointerPointer<BytePointer> to = new PointerPointer<>(4L); IntPointer step = new IntPointer(4L)) {
                for (int k = 0; k < 4; k++) {
                    from.put(k, f.data(k) == null ? null : at(f, k, k == 0 ? (long)i * high : (long)i * high / 2));
                    to.put(k, (Pointer)null);
                    step.put(k, 0);
                }

                to.put(0L, new BytePointer(px).position(px.position() + (long)i * h / n * w * 4L));
                step.put(0L, w * 4);
                sws_scale(this.parts[i], from, f.linesize(), 0, high, to, step);
            }
        });
    }

    void toPixels(BytePointer px, int w, int h, boolean flipped, BytePointer out, int tw, int th) throws IOException {
        this.ready(w, h, AV_PIX_FMT_RGBA, tw, th, AV_PIX_FMT_RGBA, AVCOL_SPC_SMPTE170M, true);
        int n = this.parts.length;
        int high = h / n;
        this.each(i -> {
            int first = flipped ? h - 1 - i * high : i * high;
            PointerPointer<BytePointer> to = new PointerPointer<>(4L);
            for (int k = 1; k < 4; k++) {
                to.put(k, (Pointer)null);
            }

            to.put(0L, new BytePointer(out).position((long)i * th / n * tw * 4L));
            try (IntPointer lines = new IntPointer(4L)) {
                lines.put(0L, tw * 4).put(1L, 0).put(2L, 0).put(3L, 0);
                run(this.parts[i], new BytePointer(px).position((long)first * w * 4L), flipped ? -w * 4 : w * 4, high, to, lines);
            }
        });
    }

    private void each(java.util.function.IntConsumer what) {
        if (this.parts.length == 1) {
            what.accept(0);
        } else {
            IntStream.range(0, this.parts.length).parallel().forEach(what);
        }
    }

    @Override
    public void close() {
        for (SwsContext c : this.parts) {
            if (c != null) {
                sws_freeContext(c);
            }
        }

        this.parts = new SwsContext[0];
    }
}
