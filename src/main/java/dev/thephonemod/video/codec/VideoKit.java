package dev.thephonemod.video.codec;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Path;

public interface VideoKit {
    // swscale writes a bit past the last row
    int SPARE = 256;

    static ByteBuffer room(int w, int h) {
        return ByteBuffer.allocateDirect(w * h * 4 + SPARE).order(ByteOrder.nativeOrder());
    }

    String encoderName();

    boolean hardware();

    Encoder encoder(int w, int h, int fps, long bits) throws IOException;

    Decoder decoder() throws IOException;

    Movie movie(Path to, int w, int h, int fps, long bits) throws IOException;

    Film open(Path from) throws IOException;

    Shrinker shrinker();

    void addSound(Path picture, short[] mono48, Path to) throws IOException;

    interface Shrinker extends AutoCloseable {
        void shrink(ByteBuffer rgba, int w, int h, boolean flipped, ByteBuffer to, int tw, int th) throws IOException;

        @Override
        void close();
    }

    interface Encoder extends AutoCloseable {
        byte[] encode(ByteBuffer rgba, int w, int h, boolean flipped, boolean key) throws IOException;

        @Override
        void close();
    }

    interface Decoder extends AutoCloseable {
        boolean decode(byte[] packet);

        int width();

        int height();

        void picture(ByteBuffer rgba, int w, int h);

        @Override
        void close();
    }

    interface Movie extends AutoCloseable {
        void add(ByteBuffer rgba, int w, int h, boolean flipped, long frame) throws IOException;

        void add(int[] argb, long frame) throws IOException;

        void finish() throws IOException;

        @Override
        void close();
    }

    interface Film extends AutoCloseable {
        int width();

        int height();

        int fps();

        int frames();

        void read(int frame, ByteBuffer rgba, int w, int h) throws IOException;

        short[] sound(int maxSeconds) throws IOException;

        @Override
        void close();
    }
}
