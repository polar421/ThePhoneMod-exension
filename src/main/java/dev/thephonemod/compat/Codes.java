package dev.thephonemod.compat;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

final class Codes {
    private Codes() {
    }

    static boolean in(String s) {
        return s != null && s.indexOf('§') >= 0;
    }

    static FormattedCharSequence read(String s) {
        return sink -> {
            Style st = Style.EMPTY;
            int i = 0;
            while (i < s.length()) {
                int c = s.codePointAt(i);
                if (c == '§') {
                    if (i + 1 < s.length()) {
                        ChatFormatting f = ChatFormatting.getByCode(s.charAt(i + 1));
                        if (f != null) {
                            st = f == ChatFormatting.RESET ? Style.EMPTY : st.applyLegacyFormat(f);
                        }
                    }

                    i += 2;
                    continue;
                }

                if (!sink.accept(i, st, c)) {
                    return false;
                }

                i += Character.charCount(c);
            }

            return true;
        };
    }
}
