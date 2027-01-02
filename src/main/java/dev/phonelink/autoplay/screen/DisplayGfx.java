package dev.phonelink.autoplay.screen;

import dev.thephonemod.ui.Gfx;

/**
 * Thin per-frame wrapper around the host Gfx. It reports the original logical phone UI size while
 * the shared base pose scales the complete UI into the selected high-resolution render target.
 */
final class DisplayGfx implements Gfx {
    private Gfx delegate;
    private int width;
    private int height;

    void reset(Gfx delegate, int width, int height) {
        this.delegate = delegate;
        this.width = width;
        this.height = height;
    }

    void pushBase(float x, float y, float scale) {
        if (delegate != null) {
            delegate.push(x, y, scale);
        }
    }

    void popBase() {
        if (delegate != null) {
            delegate.pop();
        }
    }

    void clearDelegate() {
        delegate = null;
    }

    @Override
    public int width() {
        return width;
    }

    @Override
    public int height() {
        return height;
    }

    @Override
    public void fill(int x1, int y1, int x2, int y2, int color) {
        if (delegate != null) {
            delegate.fill(x1, y1, x2, y2, color);
        }
    }

    @Override
    public void text(String text, int x, int y, int color) {
        if (delegate != null) {
            delegate.text(text, x, y, color);
        }
    }

    @Override
    public void textScaled(String text, float x, float y, float scale, int color) {
        if (delegate != null) {
            delegate.textScaled(text, x, y, scale, color);
        }
    }

    @Override
    public void image(Object texture, int x, int y, int w, int h, int u, int v,
                      int uw, int vh, int tw, int th) {
        if (delegate != null) {
            delegate.image(texture, x, y, w, h, u, v, uw, vh, tw, th);
        }
    }

    @Override
    public void camera(Object texture, int x, int y, int w, int h, int u, int v,
                      int uw, int vh, int tw, int th) {
        if (delegate != null) {
            delegate.camera(texture, x, y, w, h, u, v, uw, vh, tw, th);
        }
    }

    @Override
    public void stamp(Object texture, float x, float y, float w, float h, int u, int v,
                      int uw, int vh, int tw, int th, int color) {
        if (delegate != null) {
            delegate.stamp(texture, x, y, w, h, u, v, uw, vh, tw, th, color);
        }
    }

    @Override
    public void push(float x, float y, float scale) {
        if (delegate != null) {
            delegate.push(x, y, scale);
        }
    }

    @Override
    public void pop() {
        if (delegate != null) {
            delegate.pop();
        }
    }

    @Override
    public void pushTurned(float x, float y) {
        if (delegate != null) {
            delegate.pushTurned(x, y);
        }
    }

    @Override
    public void item(Object stack, int x, int y) {
        if (delegate != null) {
            delegate.item(stack, x, y);
        }
    }

    @Override
    public void scissor(int x1, int y1, int x2, int y2) {
        if (delegate != null) {
            delegate.scissor(x1, y1, x2, y2);
        }
    }

    @Override
    public void endScissor() {
        if (delegate != null) {
            delegate.endScissor();
        }
    }
}
