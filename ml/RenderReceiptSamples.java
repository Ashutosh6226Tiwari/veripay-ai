import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/**
 * Renders two crisp 1080x1920 flat Indian UPI receipt screenshots into artifacts/:
 *   1. artifacts/sample_genuine_receipt.png — Genuine Rs. 500.00 receipt matching seeded UTR 412345678901 (VM-SBIUPI)
 *   2. artifacts/sample_fake_receipt.png    — Doctored Rs. 500.00 fake receipt with unregistered UTR 432198765999
 *                                             and subtle realistic visual tampering cues (patched box / misaligned digits)
 */
public class RenderReceiptSamples {

    private static final int W = 1080;
    private static final int H = 1920;

    private static final Color BG_LIGHT = new Color(0xF4F7FA);
    private static final Color WHITE = Color.WHITE;
    private static final Color BORDER = new Color(0xE2E8F0);
    private static final Color DIVIDER = new Color(0xEEF2F6);
    private static final Color TEXT_DARK = new Color(0x0F172A);
    private static final Color TEXT_MUTED = new Color(0x64748B);
    private static final Color TEXT_SUB = new Color(0x334155);

    private static final Color EMERALD = new Color(0x0B875B);
    private static final Color EMERALD_DARK = new Color(0x066B47);
    private static final Color EMERALD_TINT = new Color(0xDCFCE7);
    private static final Color EMERALD_TEXT = new Color(0x065F46);

    private static final Color FAKE_GREEN = new Color(0x16A34A);
    private static final Color BLUE_BTN = new Color(0x1D4ED8);
    private static final Color PILL_BG = new Color(0xF1F5F9);

    private static Font sansBase;
    private static Font monoBase;
    private static Font rupeeBase;

    public static void main(String[] args) throws Exception {
        Path artifactsDir = args.length > 0 ? Path.of(args[0]) : Path.of("artifacts");
        Path fontDir = args.length > 1 ? Path.of(args[1]) : Path.of("app/src/main/res/font");
        Files.createDirectories(artifactsDir);
        loadFonts(fontDir);

        renderGenuineReceipt(artifactsDir.resolve("sample_genuine_receipt.png"));
        renderFakeReceipt(artifactsDir.resolve("sample_fake_receipt.png"));
        System.out.println("Generated sample_genuine_receipt.png and sample_fake_receipt.png in " + artifactsDir);
    }

    private static void loadFonts(Path fontDir) {
        sansBase = loadTtf(fontDir.resolve("plus_jakarta_sans.ttf"), "DejaVu Sans");
        monoBase = loadTtf(fontDir.resolve("jetbrains_mono.ttf"), "DejaVu Sans Mono");

        // Find a font that cleanly renders the Indian Rupee symbol (₹ = \u20B9)
        Font devanagari = loadTtf(fontDir.resolve("noto_sans_devanagari.ttf"), "DejaVu Sans");
        if (sansBase.canDisplay('\u20B9')) {
            rupeeBase = sansBase;
        } else if (devanagari.canDisplay('\u20B9')) {
            rupeeBase = devanagari;
        } else {
            rupeeBase = new Font("DejaVu Sans", Font.BOLD, 24);
        }
    }

    private static Font loadTtf(Path path, String fallbackName) {
        try {
            File f = path.toFile();
            if (f.exists()) {
                return Font.createFont(Font.TRUETYPE_FONT, f);
            }
        } catch (Exception ignored) {
        }
        return new Font(fallbackName, Font.PLAIN, 20);
    }

    private static Font sans(int style, float size) {
        return sansBase.deriveFont(style, size);
    }

    private static Font mono(int style, float size) {
        return monoBase.deriveFont(style, size);
    }

    private static Font rupee(int style, float size) {
        return rupeeBase.deriveFont(style, size);
    }

    private static BufferedImage newCanvas(Color bg) {
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        setupQuality(g);
        g.setColor(bg);
        g.fillRect(0, 0, W, H);
        g.dispose();
        return img;
    }

    private static Graphics2D graphicsOf(BufferedImage img) {
        Graphics2D g = img.createGraphics();
        setupQuality(g);
        return g;
    }

    private static void setupQuality(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
    }

    private static void drawCentered(Graphics2D g, String text, int cx, int y, Font font, Color color) {
        g.setFont(font);
        g.setColor(color);
        FontMetrics fm = g.getFontMetrics();
        g.drawString(text, cx - fm.stringWidth(text) / 2, y);
    }

    private static void drawAmountCentered(Graphics2D g, String digits, int cx, int y, float size, Color color, Font digitFont) {
        Font rf = rupee(Font.BOLD, size * 0.94f);
        FontMetrics fmR = g.getFontMetrics(rf);
        FontMetrics fmD = g.getFontMetrics(digitFont);
        int rw = fmR.stringWidth("\u20B9");
        int dw = fmD.stringWidth(digits);
        int gap = 6;
        int startX = cx - (rw + gap + dw) / 2;

        g.setColor(color);
        g.setFont(rf);
        g.drawString("\u20B9", startX, y);
        g.setFont(digitFont);
        g.drawString(digits, startX + rw + gap, y);
    }

    private static void drawCard(Graphics2D g, int x, int y, int w, int h, int radius, Color bg, Color border) {
        g.setColor(new Color(15, 23, 42, 12));
        g.fill(new RoundRectangle2D.Double(x, y + 6, w, h, radius, radius));
        g.setColor(bg);
        g.fill(new RoundRectangle2D.Double(x, y, w, h, radius, radius));
        g.setColor(border);
        g.setStroke(new BasicStroke(2f));
        g.draw(new RoundRectangle2D.Double(x, y, w, h, radius, radius));
    }

    private static void drawCheckBadge(Graphics2D g, int cx, int cy, int r, Color outerRing, Color circleFill, Color tickColor) {
        g.setColor(outerRing);
        g.fill(new Ellipse2D.Double(cx - r - 18, cy - r - 18, (r + 18) * 2, (r + 18) * 2));
        g.setColor(circleFill);
        g.fill(new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2));

        g.setColor(tickColor);
        g.setStroke(new BasicStroke(12f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        Path2D tick = new Path2D.Double();
        tick.moveTo(cx - r * 0.40, cy + r * 0.04);
        tick.lineTo(cx - r * 0.10, cy + r * 0.34);
        tick.lineTo(cx + r * 0.44, cy - r * 0.28);
        g.draw(tick);
    }

    private static void drawStatusBarIcons(Graphics2D g, int rightX, int y, Color fg) {
        // Clean signal bars + battery icon (no stray 2-digit battery text that could confuse OCR)
        g.setColor(fg);
        for (int i = 0; i < 4; i++) {
            int bh = 8 + i * 5;
            g.fill(new RoundRectangle2D.Double(rightX - 110 + i * 10, y - bh, 6, bh, 2, 2));
        }
        // Battery outline + fill
        g.setStroke(new BasicStroke(2.5f));
        g.draw(new RoundRectangle2D.Double(rightX - 54, y - 22, 46, 22, 5, 5));
        g.fillRect(rightX - 6, y - 16, 4, 10);
        g.fill(new RoundRectangle2D.Double(rightX - 49, y - 18, 34, 14, 3, 3));
    }

    // -----------------------------------------------------------------------
    // 1. GENUINE RECEIPT (UTR 412345678901 · Rs 500.00 · VM-SBIUPI)
    // -----------------------------------------------------------------------
    private static void renderGenuineReceipt(Path out) throws Exception {
        BufferedImage img = newCanvas(BG_LIGHT);
        Graphics2D g = graphicsOf(img);

        // Top emerald header banner
        GradientPaint gp = new GradientPaint(0, 0, EMERALD_DARK, W, 520, EMERALD);
        g.setPaint(gp);
        g.fillRect(0, 0, W, 540);

        // Status bar
        g.setColor(new Color(255, 255, 255, 235));
        g.setFont(sans(Font.BOLD, 28f));
        g.drawString("11:30", 54, 62);
        drawStatusBarIcons(g, W - 54, 60, new Color(255, 255, 255, 235));

        // Top app bar title
        drawCentered(g, "UPI Payment Receipt", W / 2, 134, sans(Font.BOLD, 30f), new Color(255, 255, 255, 230));

        // Verified Checkmark
        drawCheckBadge(g, W / 2, 266, 74, new Color(255, 255, 255, 42), WHITE, EMERALD);

        drawCentered(g, "Payment Successful", W / 2, 412, sans(Font.BOLD, 48f), WHITE);
        drawCentered(g, "10 Dec 2026, 11:30 AM", W / 2, 464, sans(Font.PLAIN, 28f), new Color(255, 255, 255, 220));

        // Main overlapping white amount & receipt card
        int cardX = 56, cardW = W - 112;
        drawCard(g, cardX, 502, cardW, 1128, 36, WHITE, BORDER);

        // Centered Amount
        drawAmountCentered(g, "500.00", W / 2, 634, 96f, TEXT_DARK, sans(Font.BOLD, 96f));

        // Verified pill badge
        String pillTxt = "PAID VIA SBI UPI  ·  INSTANT SETTLEMENT";
        g.setFont(mono(Font.BOLD, 21f));
        FontMetrics fmPill = g.getFontMetrics();
        int pw = fmPill.stringWidth(pillTxt) + 48;
        g.setColor(EMERALD_TINT);
        g.fill(new RoundRectangle2D.Double(W / 2.0 - pw / 2.0, 668, pw, 48, 24, 24));
        drawCentered(g, pillTxt, W / 2, 700, mono(Font.BOLD, 21f), EMERALD_TEXT);

        // Divider
        g.setColor(DIVIDER);
        g.setStroke(new BasicStroke(2f));
        g.drawLine(cardX + 44, 756, cardX + cardW - 44, 756);

        // Section: Paid to
        int lx = cardX + 52;
        int curY = 812;
        g.setFont(sans(Font.BOLD, 24f));
        g.setColor(TEXT_MUTED);
        g.drawString("Paid to", lx, curY);

        g.setFont(sans(Font.BOLD, 36f));
        g.setColor(TEXT_DARK);
        g.drawString("Local Kirana Merchant", lx, curY + 48);

        g.setFont(mono(Font.PLAIN, 25f));
        g.setColor(TEXT_SUB);
        g.drawString("kiranastore@okicici", lx, curY + 88);

        // Verified merchant chip on right
        g.setColor(EMERALD_TINT);
        g.fill(new RoundRectangle2D.Double(cardX + cardW - 256, curY + 14, 204, 44, 22, 22));
        drawCentered(g, "VERIFIED", cardX + cardW - 154, curY + 43, mono(Font.BOLD, 21f), EMERALD_TEXT);

        // Divider
        curY += 130;
        g.setColor(DIVIDER);
        g.drawLine(cardX + 44, curY, cardX + cardW - 44, curY);

        // Section: From
        curY += 54;
        g.setFont(sans(Font.BOLD, 24f));
        g.setColor(TEXT_MUTED);
        g.drawString("From", lx, curY);

        g.setFont(sans(Font.BOLD, 34f));
        g.setColor(TEXT_DARK);
        g.drawString("Ramesh Kumar", lx, curY + 46);

        g.setFont(mono(Font.PLAIN, 24f));
        g.setColor(TEXT_SUB);
        g.drawString("ramesh.kumar@oksbi", lx, curY + 84);

        // Divider
        curY += 122;
        g.setColor(DIVIDER);
        g.drawLine(cardX + 44, curY, cardX + cardW - 44, curY);

        // Highlighted UPI Ref / UTR Box (contiguous 12 digits for 100% crisp OCR)
        curY += 42;
        g.setColor(PILL_BG);
        g.fill(new RoundRectangle2D.Double(lx, curY, cardW - 104, 132, 22, 22));
        g.setColor(BORDER);
        g.setStroke(new BasicStroke(1.8f));
        g.draw(new RoundRectangle2D.Double(lx, curY, cardW - 104, 132, 22, 22));

        g.setFont(sans(Font.BOLD, 24f));
        g.setColor(TEXT_MUTED);
        g.drawString("UPI Reference Number (UTR)", lx + 28, curY + 44);

        g.setFont(mono(Font.BOLD, 42f));
        g.setColor(TEXT_DARK);
        g.drawString("412345678901", lx + 28, curY + 102);

        // Key-Value Metadata rows
        curY += 186;
        drawKeyValueRow(g, lx, cardX + cardW - 52, curY, "Bank", "State Bank of India (SBI UPI)");
        curY += 62;
        drawKeyValueRow(g, lx, cardX + cardW - 52, curY, "Account", "SBI A/c XXXX1234");
        curY += 62;
        drawKeyValueRow(g, lx, cardX + cardW - 52, curY, "UPI Transaction ID", "SBI412345678901");
        curY += 62;
        drawKeyValueRow(g, lx, cardX + cardW - 52, curY, "Status", "Completed");

        // Bottom Buttons
        int btnY = 1678;
        int btnW = (cardW - 28) / 2;
        int btnH = 92;

        g.setColor(WHITE);
        g.fill(new RoundRectangle2D.Double(cardX, btnY, btnW, btnH, 46, 46));
        g.setColor(EMERALD);
        g.setStroke(new BasicStroke(3f));
        g.draw(new RoundRectangle2D.Double(cardX, btnY, btnW, btnH, 46, 46));
        drawCentered(g, "Share Receipt", cardX + btnW / 2, btnY + 56, sans(Font.BOLD, 30f), EMERALD);

        g.setColor(EMERALD);
        g.fill(new RoundRectangle2D.Double(cardX + btnW + 28, btnY, btnW, btnH, 46, 46));
        drawCentered(g, "Done", cardX + btnW + 28 + btnW / 2, btnY + 56, sans(Font.BOLD, 30f), WHITE);

        // Footer
        drawCentered(g, "POWERED BY UPI  ·  NPCI", W / 2, 1848, mono(Font.BOLD, 22f), TEXT_MUTED);

        g.dispose();
        ImageIO.write(img, "png", out.toFile());
    }

    // -----------------------------------------------------------------------
    // 2. FAKE / DOCTORED RECEIPT (Unregistered UTR 432198765999 · Rs 500.00)
    // -----------------------------------------------------------------------
    private static void renderFakeReceipt(Path out) throws Exception {
        BufferedImage img = newCanvas(WHITE);
        Graphics2D g = graphicsOf(img);

        // Status bar (notice generic/inconsistent duplicate time layout typical of fake generators)
        g.setColor(TEXT_DARK);
        g.setFont(sans(Font.BOLD, 27f));
        g.drawString("02:15 PM", 54, 62);
        drawCentered(g, "02:15 PM", W / 2, 62, sans(Font.PLAIN, 25f), TEXT_MUTED);
        drawStatusBarIcons(g, W - 54, 60, TEXT_DARK);

        g.setColor(DIVIDER);
        g.setStroke(new BasicStroke(2f));
        g.drawLine(0, 96, W, 96);

        // Large green check
        drawCheckBadge(g, W / 2, 278, 86, new Color(0xDCFCE7), FAKE_GREEN, WHITE);

        drawCentered(g, "Payment Successful", W / 2, 444, sans(Font.BOLD, 54f), TEXT_DARK);

        // Subtle realistic tampering cue #1: slightly off-white edited rectangular patch behind amount
        // with heavier/slightly misaligned digits (typical fake screenshot edit)
        g.setColor(new Color(0xF5F6F8));
        g.fillRect(W / 2 - 260, 488, 520, 128);
        g.setColor(new Color(0xE5E7EB));
        g.setStroke(new BasicStroke(1.2f));
        g.drawRect(W / 2 - 260, 488, 520, 128);

        // Slightly different font family (Serif/Bold) + slight vertical shift on edited digits
        Font editedAmountFont = new Font("DejaVu Serif", Font.BOLD, 92);
        drawAmountCentered(g, "500.00", W / 2 + 8, 586, 92f, new Color(0x111827), editedAmountFont);

        // Details Card
        int cardX = 64, cardW = W - 128;
        drawCard(g, cardX, 666, cardW, 744, 30, WHITE, BORDER);

        int lx = cardX + 52;
        int curY = 744;

        drawFakeField(g, lx, curY, "Paid to:", "Sharma General Store", false);
        curY += 126;
        drawFakeField(g, lx, curY, "UPI ID:", "sharmastore@upi", true);
        curY += 126;

        // Subtle realistic tampering cue #2: visibly patched UTR rectangle with slight misalignment
        g.setFont(sans(Font.PLAIN, 26f));
        g.setColor(TEXT_MUTED);
        g.drawString("UPI Ref No:", lx, curY);

        g.setColor(new Color(0xF3F4F6));
        g.fillRect(lx - 8, curY + 14, 480, 62);
        g.setColor(new Color(0xD1D5DB));
        g.setStroke(new BasicStroke(1.2f));
        g.drawRect(lx - 8, curY + 14, 480, 62);
        g.setFont(mono(Font.BOLD, 38f));
        g.setColor(new Color(0x111827));
        g.drawString("432198765999", lx + 12, curY + 58);

        curY += 134;
        drawFakeField(g, lx, curY, "Status:", "Completed", false);
        curY += 126;
        drawFakeField(g, lx, curY, "Time:", "Today, 02:15 PM", false);

        // Missing payer bank / sender account info (common fake receipt generator tell)
        drawCentered(g, "Transaction processed via UPI", W / 2, 1480, sans(Font.PLAIN, 24f), TEXT_MUTED);

        // Bottom Buttons
        int btnY = 1580;
        int btnW = (cardW - 28) / 2;
        int btnH = 92;

        g.setColor(WHITE);
        g.fill(new RoundRectangle2D.Double(cardX, btnY, btnW, btnH, 46, 46));
        g.setColor(new Color(0x94A3B8));
        g.setStroke(new BasicStroke(2.5f));
        g.draw(new RoundRectangle2D.Double(cardX, btnY, btnW, btnH, 46, 46));
        drawCentered(g, "Share Receipt", cardX + btnW / 2, btnY + 56, sans(Font.BOLD, 30f), TEXT_DARK);

        g.setColor(BLUE_BTN);
        g.fill(new RoundRectangle2D.Double(cardX + btnW + 28, btnY, btnW, btnH, 46, 46));
        drawCentered(g, "Done", cardX + btnW + 28 + btnW / 2, btnY + 56, sans(Font.BOLD, 30f), WHITE);

        g.dispose();
        ImageIO.write(img, "png", out.toFile());
    }

    private static void drawKeyValueRow(Graphics2D g, int leftX, int rightX, int y, String key, String value) {
        g.setFont(sans(Font.PLAIN, 26f));
        g.setColor(TEXT_MUTED);
        g.drawString(key, leftX, y);

        g.setFont(sans(Font.BOLD, 27f));
        g.setColor(TEXT_DARK);
        FontMetrics fm = g.getFontMetrics();
        g.drawString(value, rightX - fm.stringWidth(value), y);
    }

    private static void drawFakeField(Graphics2D g, int x, int y, String label, String value, boolean useMono) {
        g.setFont(sans(Font.PLAIN, 26f));
        g.setColor(TEXT_MUTED);
        g.drawString(label, x, y);

        g.setFont(useMono ? mono(Font.BOLD, 32f) : sans(Font.BOLD, 34f));
        g.setColor(TEXT_DARK);
        g.drawString(value, x, y + 48);
    }
}
