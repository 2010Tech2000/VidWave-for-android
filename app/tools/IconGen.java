import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;

import javax.imageio.ImageIO;

/**
 * Draws the VidWave launcher icon, falls back to the website logo, and makes all
 * header, tab, drawer and player icons. Light blue theme.
 * Run: java IconGen res/drawable tools/vidwave_logo.png
 */
public class IconGen {
    private static final Color ICON = new Color(0x8CC5FF);
    private static final Color BAR = new Color(0xE8E8E8);
    private static final Color BLUE_TOP = new Color(0x4DA3FF);
    private static final Color BLUE_BOTTOM = new Color(0x1E64B4);

    public static void main(String[] args) throws Exception {
        File dir = new File(args.length > 0 ? args[0] : "res/drawable");
        dir.mkdirs();
        File logoFile = new File(args.length > 1 ? args[1] : "tools/vidwave_logo.png");
        BufferedImage logo = null;
        try {
            if (logoFile.exists()) logo = ImageIO.read(logoFile);
        } catch (Exception e) {
            logo = null;
        }
        write(dir, "icon.png", launcher(logo));
        if (logo != null) write(dir, "logo.png", logo);
        write(dir, "ic_search.png", search());
        write(dir, "ic_user.png", user());
        write(dir, "ic_more.png", more());
        write(dir, "ic_like.png", thumb(true, false));
        write(dir, "ic_like_on.png", thumb(true, true));
        write(dir, "ic_dislike.png", thumb(false, false));
        write(dir, "ic_dislike_on.png", thumb(false, true));
        write(dir, "ic_play.png", play());
        write(dir, "ic_pause.png", pause());
        write(dir, "ic_back.png", back());
        write(dir, "ic_menu.png", menu());
        write(dir, "ic_upload.png", upload());
        write(dir, "ic_playlist.png", playlist());
        write(dir, "ic_history.png", history());
        write(dir, "ic_star.png", star());
        write(dir, "ic_settings.png", settings());
        write(dir, "ic_add_channel.png", addChannel());
        write(dir, "ic_watch.png", watch());
        write(dir, "ic_subs.png", subs());
        write(dir, "avatar_default.png", avatarDefault());
        write(dir, "tab_on.png", tab(true));
        write(dir, "tab_off.png", tab(false));
        System.out.println("wrote icons to " + dir.getAbsolutePath());
    }

    private static void write(File dir, String name, BufferedImage img) throws Exception {
        ImageIO.write(img, "png", new File(dir, name));
    }

    private static Graphics2D gfx(BufferedImage img) {
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        return g;
    }

    private static void drawCentered(Graphics2D g, String text, int cx, int cy, Color color) {
        FontMetrics fm = g.getFontMetrics();
        int x = cx - fm.stringWidth(text) / 2;
        int y = cy + (fm.getAscent() - fm.getDescent()) / 2;
        g.setColor(color);
        g.drawString(text, x, y);
    }

    private static BasicStroke stroke(float w) {
        return new BasicStroke(w, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    }

    private static BufferedImage launcher(BufferedImage logo) {
        BufferedImage img = new BufferedImage(96, 96, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = gfx(img);
        RoundRectangle2D body = new RoundRectangle2D.Float(4, 4, 88, 88, 16, 16);
        g.setPaint(new GradientPaint(0, 4, new Color(0xFFFFFF), 0, 92, new Color(0xD3E4FA)));
        g.fill(body);
        g.setColor(new Color(0x9BB3E4));
        g.setStroke(new BasicStroke(2f));
        g.draw(body);
        if (logo != null) {
            double s = Math.min(78.0 / logo.getWidth(), 48.0 / logo.getHeight());
            int w = (int) Math.round(logo.getWidth() * s);
            int h = (int) Math.round(logo.getHeight() * s);
            g.drawImage(logo, (96 - w) / 2, (96 - h) / 2, w, h, null);
        } else {
            g.setFont(new Font("SansSerif", Font.BOLD, 22));
            drawCentered(g, "Vid", 48, 32, new Color(0x323232));
            RoundRectangle2D box = new RoundRectangle2D.Float(10, 48, 76, 32, 8, 8);
            g.setPaint(new GradientPaint(0, 48, new Color(0x3B6BB8), 0, 80, new Color(0x163A79)));
            g.fill(box);
            g.setFont(new Font("SansSerif", Font.BOLD, 19));
            drawCentered(g, "Wave", 48, 64, Color.WHITE);
        }
        g.dispose();
        return img;
    }

    private static BufferedImage search() {
        BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = gfx(img);
        g.setColor(BAR);
        g.setStroke(stroke(7f));
        g.draw(new Ellipse2D.Float(9, 9, 30, 30));
        g.draw(new Line2D.Float(36, 36, 54, 54));
        g.dispose();
        return img;
    }

    private static BufferedImage user() {
        BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = gfx(img);
        g.setColor(BAR);
        g.fill(new Ellipse2D.Float(21, 7, 22, 22));
        Path2D body = new Path2D.Float();
        body.moveTo(9, 58);
        body.curveTo(9, 42, 18, 34, 32, 34);
        body.curveTo(46, 34, 55, 42, 55, 58);
        body.closePath();
        g.fill(body);
        g.dispose();
        return img;
    }

    private static BufferedImage more() {
        BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = gfx(img);
        g.setColor(BAR);
        g.setStroke(new BasicStroke(5f));
        g.draw(new Ellipse2D.Float(7, 7, 50, 50));
        Path2D tri = new Path2D.Float();
        tri.moveTo(20, 24);
        tri.lineTo(44, 24);
        tri.lineTo(32, 42);
        tri.closePath();
        g.fill(tri);
        g.dispose();
        return img;
    }

    private static BufferedImage thumb(boolean up, boolean on) {
        BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = gfx(img);
        if (!up) {
            g.translate(0, 64);
            g.scale(1, -1);
        }
        Color c1 = on ? new Color(0x8CC5FF) : new Color(0xFFFFFF);
        Color c2 = on ? new Color(0x2B7CE0) : new Color(0xB4B4B4);
        g.setPaint(new GradientPaint(0, 6, c1, 0, 58, c2));
        g.fill(new RoundRectangle2D.Float(4, 29, 12, 27, 3, 3));

        Path2D p = new Path2D.Float();
        p.moveTo(18, 56);
        p.lineTo(18, 29);
        p.lineTo(27, 29);
        p.curveTo(29, 21, 31, 12, 35, 7);
        p.curveTo(38, 4, 43, 6, 42, 11);
        p.lineTo(38, 29);
        p.lineTo(49, 29);
        p.curveTo(55, 29, 58, 34, 56, 39);
        p.lineTo(52, 49);
        p.curveTo(51, 53, 48, 56, 44, 56);
        p.closePath();
        g.fill(p);
        g.dispose();
        return img;
    }

    private static BufferedImage tab(boolean on) {
        BufferedImage img = new BufferedImage(64, 76, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = gfx(img);
        if (on) {
            g.setPaint(new GradientPaint(0, 0, new Color(0x394557), 0, 70, new Color(0x1D2530)));
        } else {
            g.setPaint(new GradientPaint(0, 0, new Color(0x272727), 0, 76, new Color(0x161616)));
        }
        g.fillRect(0, 0, 64, 76);
        if (on) {
            g.setColor(BLUE_TOP);
            g.fillRect(0, 70, 64, 6);
            g.setColor(new Color(0x4A5D73));
            g.drawRect(0, 0, 63, 69);
        } else {
            g.setColor(new Color(0x0A0A0A));
            g.drawRect(0, 0, 63, 75);
        }
        g.dispose();
        return img;
    }

    private static BufferedImage play() {
        BufferedImage img = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = gfx(img);
        g.setColor(new Color(0x99000000));
        g.fill(new Ellipse2D.Float(4, 4, 120, 120));
        g.setColor(new Color(0xCCFFFFFF));
        g.setStroke(new BasicStroke(4f));
        g.draw(new Ellipse2D.Float(7, 7, 114, 114));
        g.setColor(Color.WHITE);
        Path2D tri = new Path2D.Float();
        tri.moveTo(52, 39);
        tri.lineTo(52, 89);
        tri.lineTo(91, 64);
        tri.closePath();
        g.fill(tri);
        g.dispose();
        return img;
    }

    private static BufferedImage pause() {
        BufferedImage img = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = gfx(img);
        g.setColor(new Color(0x99000000));
        g.fill(new Ellipse2D.Float(4, 4, 120, 120));
        g.setColor(new Color(0xCCFFFFFF));
        g.setStroke(new BasicStroke(4f));
        g.draw(new Ellipse2D.Float(7, 7, 114, 114));
        g.setColor(Color.WHITE);
        g.fill(new RoundRectangle2D.Float(42, 38, 14, 52, 4, 4));
        g.fill(new RoundRectangle2D.Float(72, 38, 14, 52, 4, 4));
        g.dispose();
        return img;
    }

    private static BufferedImage back() {
        BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = gfx(img);
        g.setColor(BAR);
        g.setStroke(stroke(7f));
        g.draw(new Line2D.Float(54, 32, 16, 32));
        Path2D head = new Path2D.Float();
        head.moveTo(30, 14);
        head.lineTo(12, 32);
        head.lineTo(30, 50);
        g.draw(head);
        g.dispose();
        return img;
    }

    private static BufferedImage menu() {
        BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = gfx(img);
        g.setColor(BAR);
        g.fill(new RoundRectangle2D.Float(10, 15, 44, 6, 6, 6));
        g.fill(new RoundRectangle2D.Float(10, 29, 44, 6, 6, 6));
        g.fill(new RoundRectangle2D.Float(10, 43, 44, 6, 6, 6));
        g.dispose();
        return img;
    }

    private static BufferedImage upload() {
        BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = gfx(img);
        g.setColor(ICON);
        g.setStroke(stroke(6f));
        g.draw(new Line2D.Float(32, 11, 32, 39));
        Path2D head = new Path2D.Float();
        head.moveTo(18, 25);
        head.lineTo(32, 11);
        head.lineTo(46, 25);
        g.draw(head);
        Path2D tray = new Path2D.Float();
        tray.moveTo(11, 42);
        tray.lineTo(11, 53);
        tray.lineTo(53, 53);
        tray.lineTo(53, 42);
        g.draw(tray);
        g.dispose();
        return img;
    }

    private static BufferedImage playlist() {
        BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = gfx(img);
        g.setColor(ICON);
        g.setStroke(stroke(5f));
        g.draw(new Line2D.Float(24, 17, 55, 17));
        g.draw(new Line2D.Float(24, 32, 55, 32));
        g.draw(new Line2D.Float(24, 47, 55, 47));
        Path2D tri = new Path2D.Float();
        tri.moveTo(5, 20);
        tri.lineTo(5, 44);
        tri.lineTo(20, 32);
        tri.closePath();
        g.fill(tri);
        g.dispose();
        return img;
    }

    private static BufferedImage history() {
        BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = gfx(img);
        g.setColor(ICON);
        g.setStroke(stroke(5f));
        g.draw(new Ellipse2D.Float(9, 9, 46, 46));
        g.draw(new Line2D.Float(32, 32, 32, 17));
        g.draw(new Line2D.Float(32, 32, 43, 39));
        g.dispose();
        return img;
    }

    private static BufferedImage star() {
        BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = gfx(img);
        Path2D p = new Path2D.Float();
        int cx = 32, cy = 33;
        for (int i = 0; i < 10; i++) {
            double r = (i % 2 == 0) ? 24 : 10;
            double a = Math.toRadians(-90 + i * 36);
            double x = cx + Math.cos(a) * r;
            double y = cy + Math.sin(a) * r;
            if (i == 0) p.moveTo(x, y);
            else p.lineTo(x, y);
        }
        p.closePath();
        g.setColor(ICON);
        g.fill(p);
        g.dispose();
        return img;
    }

    private static BufferedImage settings() {
        BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = gfx(img);
        g.setColor(ICON);
        g.setStroke(stroke(6f));
        g.draw(new Ellipse2D.Float(16, 16, 32, 32));
        for (int i = 0; i < 8; i++) {
            double a = Math.toRadians(i * 45);
            g.draw(new Line2D.Float(
                    (float) (32 + Math.cos(a) * 17), (float) (32 + Math.sin(a) * 17),
                    (float) (32 + Math.cos(a) * 25), (float) (32 + Math.sin(a) * 25)));
        }
        g.dispose();
        return img;
    }

    private static BufferedImage addChannel() {
        BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = gfx(img);
        g.setColor(ICON);
        g.fill(new Ellipse2D.Float(8, 10, 16, 16));
        Path2D body = new Path2D.Float();
        body.moveTo(3, 54);
        body.curveTo(3, 38, 10, 31, 16, 31);
        body.curveTo(22, 31, 29, 38, 29, 54);
        body.closePath();
        g.fill(body);
        g.setStroke(stroke(6f));
        g.draw(new Line2D.Float(50, 16, 50, 42));
        g.draw(new Line2D.Float(37, 29, 63, 29));
        g.dispose();
        return img;
    }

    private static BufferedImage watch() {
        BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = gfx(img);
        g.setColor(ICON);
        g.setStroke(stroke(5f));
        g.draw(new RoundRectangle2D.Float(7, 12, 50, 32, 8, 8));
        Path2D tri = new Path2D.Float();
        tri.moveTo(27, 20);
        tri.lineTo(27, 36);
        tri.lineTo(41, 28);
        tri.closePath();
        g.fill(tri);
        g.draw(new Line2D.Float(22, 53, 42, 53));
        g.draw(new Line2D.Float(32, 44, 32, 53));
        g.dispose();
        return img;
    }

    private static BufferedImage subs() {
        BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = gfx(img);
        g.setColor(ICON);
        g.setStroke(stroke(5f));
        g.draw(new RoundRectangle2D.Float(15, 7, 41, 26, 7, 7));
        g.draw(new RoundRectangle2D.Float(7, 21, 43, 32, 7, 7));
        Path2D tri = new Path2D.Float();
        tri.moveTo(23, 29);
        tri.lineTo(23, 46);
        tri.lineTo(38, 37.5);
        tri.closePath();
        g.fill(tri);
        g.dispose();
        return img;
    }

    private static BufferedImage avatarDefault() {
        BufferedImage img = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = gfx(img);
        g.setColor(new Color(0x8CC5FF));
        g.fill(new Ellipse2D.Float(44, 22, 40, 40));
        Path2D body = new Path2D.Float();
        body.moveTo(24, 112);
        body.curveTo(24, 78, 42, 66, 64, 66);
        body.curveTo(86, 66, 104, 78, 104, 112);
        body.closePath();
        g.fill(body);
        g.dispose();
        return img;
    }
}
