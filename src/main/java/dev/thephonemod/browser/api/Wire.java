package dev.thephonemod.browser.api;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public final class Wire {
    public final DataInputStream in;
    private final DataOutputStream out;

    public static InetAddress here() throws IOException {
        return InetAddress.getByAddress(new byte[]{127, 0, 0, 1});
    }

    public Wire(Socket s) throws IOException {
        s.setTcpNoDelay(true);
        this.in = new DataInputStream(new BufferedInputStream(s.getInputStream(), 65536));
        this.out = new DataOutputStream(new BufferedOutputStream(s.getOutputStream(), 65536));
    }

    public synchronized boolean send(String what, int page, Object... parts) {
        try {
            this.out.writeUTF(what);
            this.out.writeInt(page);
            for (Object p : parts) {
                this.put(p);
            }

            this.out.flush();
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private void put(Object p) throws IOException {
        if (p instanceof Integer i) {
            this.out.writeInt(i);
        } else if (p instanceof Long l) {
            this.out.writeLong(l);
        } else if (p instanceof Double d) {
            this.out.writeDouble(d);
        } else if (p instanceof Boolean b) {
            this.out.writeBoolean(b);
        } else if (p instanceof List<?> l) {
            this.out.writeInt(l.size());
            for (Object o : l) {
                this.put(o);
            }
        } else if (p == null) {
            this.out.writeInt(-1);
        } else {
            byte[] b = p.toString().getBytes(StandardCharsets.UTF_8);
            this.out.writeInt(b.length);
            this.out.write(b);
        }
    }

    public String text() throws IOException {
        int n = this.in.readInt();
        return n < 0 ? null : new String(this.in.readNBytes(n), StandardCharsets.UTF_8);
    }

    public List<String> texts() throws IOException {
        int n = this.in.readInt();
        if (n < 0) {
            return null;
        }

        List<String> all = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            all.add(this.text());
        }

        return all;
    }
}
