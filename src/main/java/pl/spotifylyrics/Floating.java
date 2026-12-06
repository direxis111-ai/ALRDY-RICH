package pl.spotifylyrics;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Style;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** Linijki tekstu pojawiające się w losowych miejscach ekranu i znikające po kilku sekundach. */
public final class Floating {
    private Floating() {}

    private record Item(String text, float x, float y, float scale, int tw, long born) {
        float w() { return (tw + 8) * scale; }
        float h() { return 15 * scale; }
    }

    private static final List<Item> items = new ArrayList<>();
    private static String lastTid = "";
    private static int lastIdx = -2;

    public static void tick(String tid, int idx, String text, Config cfg, TextRenderer tr, Style st) {
        if (!tid.equals(lastTid)) {
            lastTid = tid;
            lastIdx = idx;
            return;
        }
        if (idx == lastIdx) return;
        lastIdx = idx;
        if (text == null || text.isBlank()) return;
        spawn(text, cfg, tr, st);
    }

    private static boolean overlaps(float x, float y, float w, float h, float ox, float oy, float ow, float oh) {
        return x < ox + ow && x + w > ox && y < oy + oh && y + h > oy;
    }

    private static void spawn(String text, Config cfg, TextRenderer tr, Style st) {
        MinecraftClient mc = MinecraftClient.getInstance();
        int sw = mc.getWindow().getScaledWidth();
        int sh = mc.getWindow().getScaledHeight();
        ThreadLocalRandom rnd = ThreadLocalRandom.current();

        int tw = Hud.tw(tr, text, st);
        float scale = 1.0f + rnd.nextFloat() * 0.5f;
        float maxW = sw - 24;
        if ((tw + 8) * scale > maxW) scale = Math.max(0.5f, maxW / (tw + 8));
        float w = (tw + 8) * scale, h = 15 * scale;

        float bx = 6, by = sh * 0.1f;
        for (int attempt = 0; attempt < 14; attempt++) {
            float x = 6 + rnd.nextFloat() * Math.max(1, sw - w - 12);
            float y = sh * 0.10f + rnd.nextFloat() * Math.max(1, sh * 0.65f - h);
            bx = x;
            by = y;
            boolean ok = !overlaps(x, y, w, h, cfg.x, cfg.y, Hud.boxW(cfg), Hud.boxH(cfg));
            for (Item it : items) {
                if (overlaps(x, y, w, h, it.x, it.y, it.w(), it.h())) { ok = false; break; }
            }
            if (ok) break;
        }
        items.add(new Item(text, bx, by, scale, tw, System.nanoTime()));
        while (items.size() > 8) items.remove(0);
    }

    public static void render(DrawContext ctx, Config cfg, TextRenderer tr, Style st) {
        long now = System.nanoTime();
        float life = Math.max(1f, cfg.floatingSeconds);
        Theme th = Theme.byName(cfg.theme);
        Iterator<Item> it = items.iterator();
        while (it.hasNext()) {
            Item i = it.next();
            float age = (now - i.born) / 1_000_000_000f;
            if (age >= life) { it.remove(); continue; }
            float a = Math.min(1f, age / 0.3f) * Math.min(1f, (life - age) / 1.0f);
            if (a < 0.05f) continue;
            float drift = -8f * (age / life);

            MatrixStack m = ctx.getMatrices();
            m.push();
            m.translate(i.x, i.y + drift, 0f);
            m.scale(i.scale, i.scale, 1f);
            Rounded.box(ctx, 0, 0, i.tw + 8, 15, 4, Hud.alpha(th.bg(), a), Hud.alpha(th.border(), a));
            ctx.drawText(tr, Hud.T(i.text, st), 4, 4, Hud.alpha(th.accent(), a), true);
            m.pop();
        }
    }
}
