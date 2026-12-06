package pl.spotifylyrics;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

public class SettingsScreen extends Screen {
    private final Screen parent;
    private ButtonWidget modBtn, lyrBtn, karaokeBtn, animBtn, fontBtn, boldBtn, floatBtn, scaleBtn, offsetBtn;
    private final List<ButtonWidget> themeBtns = new ArrayList<>();
    private boolean dragging;
    private double grabX, grabY;
    private int colX;

    public SettingsScreen(Screen parent) {
        super(Text.literal("Spotify Lyrics HUD"));
        this.parent = parent;
    }

    private ButtonWidget btn(int x, int y, int w, Runnable action) {
        return addDrawableChild(ButtonWidget.builder(Text.empty(), b -> {
            action.run();
            refresh();
        }).dimensions(x, y, w, 20).build());
    }

    @Override
    protected void init() {
        Config cfg = Config.get();
        int w = 276;
        int hw = (w - 4) / 2;
        colX = this.width - w - 12;
        int x = colX;

        addDrawableChild(ButtonWidget.builder(Text.literal("Piosenka zaczęła się od nowa (resync)"), b -> SpotifyService.resync())
                .dimensions(x, 14, w, 20).build());

        modBtn = btn(x, 38, hw, () -> cfg.enabled = !cfg.enabled);
        lyrBtn = btn(x + hw + 4, 38, hw, () -> cfg.showLyrics = !cfg.showLyrics);

        karaokeBtn = btn(x, 60, hw, () -> cfg.karaoke = !cfg.karaoke);
        animBtn = btn(x + hw + 4, 60, hw, () -> cfg.animations = !cfg.animations);

        fontBtn = btn(x, 82, hw, () -> {
            int cur = 0;
            for (int i = 0; i < Hud.FONTS.length; i++) if (Hud.FONTS[i][0].equals(cfg.font)) cur = i;
            cfg.font = Hud.FONTS[(cur + 1) % Hud.FONTS.length][0];
        });
        boldBtn = btn(x + hw + 4, 82, hw, () -> cfg.bold = !cfg.bold);

        floatBtn = btn(x, 104, w, () -> cfg.floating = !cfg.floating);

        themeBtns.clear();
        List<Theme> themes = Theme.all();
        int tbw = (w - 6) / 3;
        for (int i = 0; i < themes.size(); i++) {
            Theme th = themes.get(i);
            int bx = x + (i % 3) * (tbw + 3);
            int by = 139 + (i / 3) * 22;
            themeBtns.add(btn(bx, by, tbw, () -> cfg.theme = th.name()));
        }

        int rowY = 139 + ((themes.size() + 2) / 3) * 22 + 4;

        btn(x, rowY, 30, () -> cfg.scale = Math.max(0.5f, Math.round((cfg.scale - 0.1f) * 10) / 10f))
                .setMessage(Text.literal("-"));
        scaleBtn = btn(x + 32, rowY, w - 64, () -> cfg.scale = 1.0f);
        btn(x + w - 30, rowY, 30, () -> cfg.scale = Math.min(2.0f, Math.round((cfg.scale + 0.1f) * 10) / 10f))
                .setMessage(Text.literal("+"));

        rowY += 22;
        btn(x, rowY, 30, () -> cfg.lyricsOffsetMs = Math.max(-60000, cfg.lyricsOffsetMs - 500))
                .setMessage(Text.literal("-"));
        offsetBtn = btn(x + 32, rowY, w - 64, () -> cfg.lyricsOffsetMs = 0);
        btn(x + w - 30, rowY, 30, () -> cfg.lyricsOffsetMs = Math.min(60000, cfg.lyricsOffsetMs + 500))
                .setMessage(Text.literal("+"));

        rowY += 26;
        addDrawableChild(ButtonWidget.builder(Text.literal("Gotowe"), b -> close())
                .dimensions(x, rowY, w, 20).build());

        refresh();
    }

    private static String onOff(boolean b) {
        return b ? "WŁ" : "WYŁ";
    }

    private void refresh() {
        Config cfg = Config.get();
        modBtn.setMessage(Text.literal("Mod: " + onOff(cfg.enabled)));
        lyrBtn.setMessage(Text.literal("Tekst: " + onOff(cfg.showLyrics)));
        karaokeBtn.setMessage(Text.literal("Karaoke: " + onOff(cfg.karaoke)));
        animBtn.setMessage(Text.literal("Animacje: " + onOff(cfg.animations)));
        String fontName = Hud.FONTS[0][1];
        for (String[] f : Hud.FONTS) if (f[0].equals(cfg.font)) fontName = f[1];
        fontBtn.setMessage(Text.literal("Czcionka: " + fontName));
        boldBtn.setMessage(Text.literal("Pogrubienie: " + onOff(cfg.bold)));
        floatBtn.setMessage(Text.literal("Napisy w losowych miejscach: " + onOff(cfg.floating)));
        scaleBtn.setMessage(Text.literal("Rozmiar: " + Math.round(cfg.scale * 100) + "% (klik = reset)"));
        offsetBtn.setMessage(Text.literal("Synchro: " + cfg.lyricsOffsetMs + " ms (klik = reset)"));
        List<Theme> themes = Theme.all();
        for (int i = 0; i < themeBtns.size() && i < themes.size(); i++) {
            Theme th = themes.get(i);
            String label = (th.name().equals(cfg.theme) ? "▶ " : "") + th.name();
            themeBtns.get(i).setMessage(Text.literal(label).styled(s -> s.withColor(th.accent() & 0xFFFFFF)));
        }
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        ctx.drawTextWithShadow(this.textRenderer, "Motyw:", colX, 128, 0xFFFFFFFF);
        ctx.drawTextWithShadow(this.textRenderer, "Przeciągnij okienko myszką, żeby zmienić jego pozycję",
                12, this.height - 28, 0xFFAAAAAA);
        ctx.drawTextWithShadow(this.textRenderer, SpotifyService.status, 12, this.height - 16, 0xFFFFFFFF);
        Hud.render(ctx, true);
    }

    private boolean overHud(double mx, double my) {
        Config c = Config.get();
        return mx >= c.x && mx <= c.x + Hud.boxW(c) && my >= c.y && my <= c.y + Hud.boxH(c);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && overHud(mouseX, mouseY)) {
            dragging = true;
            grabX = mouseX - Config.get().x;
            grabY = mouseY - Config.get().y;
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if (dragging) {
            Config c = Config.get();
            c.x = (int) Math.max(0, Math.min(this.width - Hud.boxW(c), mouseX - grabX));
            c.y = (int) Math.max(0, Math.min(this.height - Hud.boxH(c), mouseY - grabY));
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (dragging) {
            dragging = false;
            Config.save();
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public void close() {
        Config.save();
        this.client.setScreen(parent);
    }
}
