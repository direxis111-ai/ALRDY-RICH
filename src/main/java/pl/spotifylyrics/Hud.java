package pl.spotifylyrics;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;

/** Rysuje okienko z piosenką i tekstem. Rozmiar bazowy 190 px, skalowany ustawieniem "scale". */
public final class Hud {
    private Hud() {}

    public static final int W = 190;

    /** {id czcionki Minecrafta, nazwa w GUI} */
    public static final String[][] FONTS = {
            {"default", "Standardowa"}, {"uniform", "Unifont"}, {"alt", "Zaklęcia"}, {"illageralt", "Illager"}};

    private static final List<LyricLine> DEMO = List.of(
            new LyricLine(0, "To jest przykładowy tekst piosenki"),
            new LyricLine(4000, "Tak będą wyglądać linijki w grze"),
            new LyricLine(8000, "Przeciągnij okienko myszką, żeby je przesunąć"),
            new LyricLine(12000, "Zmień motyw przyciskami obok"));

    private static String animTid = "";
    private static int animIdx = -2;
    private static boolean animActive = false;
    private static long animStart = 0;

    // ---------- pomocnicze ----------

    public static Style style(Config c) {
        String id = "default";
        for (String[] f : FONTS) if (f[0].equals(c.font)) id = f[0];
        Style s = Style.EMPTY.withFont(Identifier.of("minecraft", id));
        if (c.bold) s = s.withBold(true);
        return s;
    }

    public static Text T(String s, Style st) {
        return Text.literal(s).setStyle(st);
    }

    public static int tw(TextRenderer tr, String s, Style st) {
        return tr.getWidth(T(s, st));
    }

    public static int alpha(int c, float f) {
        return ((int) ((c >>> 24) * Math.max(0f, Math.min(1f, f))) << 24) | (c & 0xFFFFFF);
    }

    private static int lerp(int a, int b, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int r = 0;
        for (int sh = 24; sh >= 0; sh -= 8) {
            int x = (a >>> sh) & 0xFF, y = (b >>> sh) & 0xFF;
            r |= ((int) (x + (y - x) * t) & 0xFF) << sh;
        }
        return r;
    }

    private static String fit(TextRenderer tr, String s, int max, Style st) {
        if (tw(tr, s, st) <= max) return s;
        String r = s;
        while (!r.isEmpty() && tw(tr, r + "…", st) > max) r = r.substring(0, r.length() - 1);
        return r + "…";
    }

    private static List<String> wrap(TextRenderer tr, String s, int max, Style st, int maxLines) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String word : s.split(" ")) {
            String test = cur.length() == 0 ? word : cur + " " + word;
            if (cur.length() == 0 || tw(tr, test, st) <= max) {
                cur = new StringBuilder(test);
            } else {
                out.add(cur.toString());
                cur = new StringBuilder(word);
            }
        }
        if (cur.length() > 0) out.add(cur.toString());
        if (out.size() > maxLines) {
            List<String> cut = new ArrayList<>(out.subList(0, maxLines));
            cut.set(maxLines - 1, cut.get(maxLines - 1) + " …");
            out = cut;
        }
        List<String> res = new ArrayList<>();
        for (String l : out) res.add(fit(tr, l, max, st));
        return res;
    }

    private static void centered(DrawContext ctx, TextRenderer tr, String s, int y, int color, Style st) {
        ctx.drawText(tr, T(s, st), (W - tw(tr, s, st)) / 2, y, color, false);
    }

    /** Rysuje linijkę, w której pierwsze n znaków jest "wyśpiewane" (płynne wypełnienie). */
    private static void drawKaraoke(DrawContext ctx, TextRenderer tr, String s, int x, int y,
                                    int base, int sung, double n, Style st) {
        ctx.drawText(tr, T(s, st), x, y, base, false);
        if (n <= 0) return;
        if (n >= s.length()) {
            ctx.drawText(tr, T(s, st), x, y, sung, false);
            return;
        }
        int whole = (int) Math.floor(n);
        if (whole > 0) ctx.drawText(tr, T(s.substring(0, whole), st), x, y, sung, false);
        int px = x + tw(tr, s.substring(0, whole), st);
        ctx.drawText(tr, T(s.substring(whole, whole + 1), st), px, y, lerp(base, sung, (float) (n - whole)), false);
    }

    // ---------- układ ----------

    public static int baseHeight(Config c) {
        return c.showLyrics ? 92 : 38;
    }

    public static int boxW(Config c) {
        return Math.round(W * c.scale);
    }

    public static int boxH(Config c) {
        return Math.round(baseHeight(c) * c.scale);
    }

    public static void renderHud(DrawContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.options.hudHidden || mc.currentScreen instanceof SettingsScreen) return;
        if (!Config.get().enabled) return;
        render(ctx, false);
    }

    public static void render(DrawContext ctx, boolean preview) {
        Config cfg = Config.get();
        Theme th = Theme.byName(cfg.theme);
        SpotifyService.Track t = SpotifyService.track;

        String tid, title, artist;
        long pos, dur;
        boolean playing;
        List<LyricLine> lines;
        int lstate;
        if (t != null) {
            tid = t.id;
            title = t.title;
            artist = t.artist;
            pos = t.position();
            dur = t.durationMs;
            playing = t.playing;
            lines = t.lyrics;
            lstate = t.lyricsState;
        } else if (preview) {
            tid = "demo";
            title = "Przykładowa piosenka";
            artist = "Wykonawca";
            dur = 16000;
            pos = System.currentTimeMillis() % 16000;
            playing = true;
            lines = DEMO;
            lstate = 1;
        } else {
            return;
        }

        long p = pos + cfg.lyricsOffsetMs;
        int idx = -1;
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).timeMs() <= p) idx = i;
            else break;
        }

        // animacja przejścia (ease-out, ~280 ms) - liczona co klatkę, więc płynna
        long nowN = System.nanoTime();
        if (!tid.equals(animTid)) {
            animTid = tid;
            animIdx = idx;
            animActive = false;
        } else if (idx != animIdx) {
            animIdx = idx;
            animStart = nowN;
            animActive = true;
        }
        float a = (!cfg.animations || !animActive) ? 1f : Math.min(1f, (nowN - animStart) / 280_000_000f);
        float e = 1f - (1f - a) * (1f - a) * (1f - a);

        MinecraftClient mc = MinecraftClient.getInstance();
        TextRenderer tr = mc.textRenderer;
        Style st = style(cfg);
        int h = baseHeight(cfg);

        MatrixStack m = ctx.getMatrices();
        m.push();
        m.translate(cfg.x, cfg.y, 0f);
        m.scale(cfg.scale, cfg.scale, 1f);

        Rounded.box(ctx, 0, 0, W, h, 8, th.bg(), th.border());

        ctx.drawText(tr, "♫", 8, 12, th.accent(), false);
        ctx.drawText(tr, T(fit(tr, title, W - 34, st), st), 22, 7, th.text(), true);
        ctx.drawText(tr, T(fit(tr, artist + (playing ? "" : "  (pauza)"), W - 34, st), st), 22, 18, th.dim(), false);

        int bx = 8, by = 31, bw = W - 16;
        Rounded.fill(ctx, bx, by, bw, 3, 1, (th.border() & 0x00FFFFFF) | 0x66000000);
        int filled = dur > 0 ? (int) (bw * Math.min(1.0, (double) pos / dur)) : 0;
        if (filled >= 2) Rounded.fill(ctx, bx, by, filled, 3, 1, th.accent());

        if (cfg.showLyrics) {
            ctx.fill(10, 37, W - 10, 38, (th.border() & 0x00FFFFFF) | 0x55000000);
            int ly = 42;
            if (lstate == 0) {
                centered(ctx, tr, "Ładowanie tekstu...", ly + 22, th.dim(), st);
            } else if (lstate == 2 || lines.isEmpty()) {
                centered(ctx, tr, "Brak zsynchronizowanego tekstu", ly + 22, th.dim(), st);
            } else {
                String prev = idx - 1 >= 0 ? lines.get(idx - 1).text() : "";
                String cur = idx >= 0 ? lines.get(idx).text() : "♪";
                String next = idx + 1 < lines.size() ? lines.get(idx + 1).text() : "";
                if (cur == null || cur.isBlank()) cur = "♪";
                if (prev == null || prev.isBlank()) prev = idx - 1 >= 0 ? "♪" : "";
                if (next == null || next.isBlank()) next = idx + 1 < lines.size() ? "♪" : "";

                int shift = Math.round((1f - e) * 6f);

                // poprzednia: z akcentu przygasa do koloru "dim"
                centered(ctx, tr, fit(tr, prev, W - 20, st), ly + shift, lerp(th.accent(), th.dim(), e), st);

                // aktualna (karaoke)
                List<String> wr = wrap(tr, cur, W - 20, st, 2);
                int n = wr.size();
                int cy = ly + 12 + (n == 1 ? 5 : 0) + shift;
                int total = 0;
                for (String s : wr) total += s.length();

                boolean karaoke = cfg.karaoke && idx >= 0;
                double sungChars = 0;
                if (karaoke) {
                    long start = lines.get(idx).timeMs();
                    long nextT = idx + 1 < lines.size() ? lines.get(idx + 1).timeMs() : start + 4000;
                    long span = Math.min(Math.max(1, nextT - start), Math.max(1200L, total * 75L));
                    sungChars = Math.max(0.0, Math.min(1.0, (p - start) / (double) span)) * total;
                }
                int base = karaoke ? lerp(th.dim(), th.text(), e) : lerp(th.dim(), th.accent(), e);
                int off = 0;
                for (int i = 0; i < n; i++) {
                    String ln = wr.get(i);
                    int x = (W - tw(tr, ln, st)) / 2;
                    if (karaoke) drawKaraoke(ctx, tr, ln, x, cy + i * 10, base, th.accent(), sungChars - off, st);
                    else ctx.drawText(tr, T(ln, st), x, cy + i * 10, base, true);
                    off += ln.length();
                }

                // następna: wsuwa się i rozjaśnia
                centered(ctx, tr, fit(tr, next, W - 20, st), ly + 34 + shift, alpha(th.dim(), e), st);
            }
        }
        m.pop();

        if (cfg.floating) {
            if (lstate == 1 && !lines.isEmpty()) {
                Floating.tick(tid, idx, idx >= 0 ? lines.get(idx).text() : "", cfg, tr, st);
            }
            Floating.render(ctx, cfg, tr, st);
        }
    }
}
