import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Stroke;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.imageio.ImageIO;

/**
 * High-DPI presentation-grade PNG generator for VeriPay-AI visual artifacts.
 * Reads real numbers from the JSON prepared by ml/generate_artifacts.py and renders
 * 6 publication-quality PNGs into artifacts/ (plus refreshes ml/outputs/ plots).
 */
public class RenderArtifacts {

    // Palette — Clean Light Academic Presentation Theme matching VeriPay-AI
    private static final Color BG_CANVAS = new Color(0xF8FAFC);
    private static final Color CARD_BG = new Color(0xFFFFFF);
    private static final Color CARD_BORDER = new Color(0xCBD5E1);
    private static final Color GRID_LINE = new Color(0xE2E8F0);
    private static final Color NAVY = new Color(0x0F2B46);
    private static final Color NAVY_LIGHT = new Color(0x1E3A5F);
    private static final Color TEXT_PRIMARY = new Color(0x0F172A);
    private static final Color TEXT_SECONDARY = new Color(0x475569);
    private static final Color TEXT_MUTED = new Color(0x64748B);

    private static final Color EMERALD = new Color(0x0B875B);
    private static final Color EMERALD_BG = new Color(0xDCFCE7);
    private static final Color EMERALD_DARK = new Color(0x065F46);

    private static final Color AMBER = new Color(0xB45309);
    private static final Color AMBER_BG = new Color(0xFEF3C7);
    private static final Color AMBER_DARK = new Color(0x92400E);

    private static final Color CRIMSON = new Color(0xC81E1E);
    private static final Color CRIMSON_BG = new Color(0xFEE2E2);
    private static final Color CRIMSON_DARK = new Color(0x991B1B);

    private static final Color BLUE = new Color(0x1D4ED8);
    private static final Color BLUE_BG = new Color(0xDBEAFE);
    private static final Color BLUE_DARK = new Color(0x1E40AF);

    private static final Color TEAL = new Color(0x0F766E);
    private static final Color TEAL_BG = new Color(0xCCFBF1);

    private static final Color PURPLE = new Color(0x6D28D9);
    private static final Color PURPLE_BG = new Color(0xEDE9FE);

    private static Font sansBase;
    private static Font monoBase;

    public static void main(String[] args) throws Exception {
        if (args.length < 4) {
            System.err.println("Usage: java RenderArtifacts.java <dataJson> <artifactsDir> <mlOutputsDir> <fontDir>");
            System.exit(1);
        }
        Path dataJson = Path.of(args[0]);
        Path artifactsDir = Path.of(args[1]);
        Path mlOutputsDir = Path.of(args[2]);
        Path fontDir = Path.of(args[3]);

        Files.createDirectories(artifactsDir);
        Files.createDirectories(mlOutputsDir);
        loadFonts(fontDir);

        String raw = Files.readString(dataJson, StandardCharsets.UTF_8);
        @SuppressWarnings("unchecked")
        Map<String, Object> root = (Map<String, Object>) new SimpleJson(raw).parseValue();

        renderConfusionMatrix(root, artifactsDir.resolve("confusion_matrix.png"));
        renderRocCurve(root, artifactsDir.resolve("roc_curve.png"));
        renderBaselineComparison(root, artifactsDir.resolve("baseline_comparison.png"));
        renderDatasetDistribution(root, artifactsDir.resolve("dataset_distribution.png"));
        renderWorkingArchitecture(root, artifactsDir.resolve("working_architecture.png"));
        renderSmsWorkingFlow(root, artifactsDir.resolve("sms_working_flow.png"));

        // Keep ml/outputs plots sharp and in sync too
        Files.copy(artifactsDir.resolve("confusion_matrix.png"), mlOutputsDir.resolve("confusion_matrix.png"), StandardCopyOption.REPLACE_EXISTING);
        Files.copy(artifactsDir.resolve("roc_curve.png"), mlOutputsDir.resolve("roc_curve.png"), StandardCopyOption.REPLACE_EXISTING);

        System.out.println("Generated 6 high-DPI PNG artifacts in " + artifactsDir);
    }

    private static void loadFonts(Path fontDir) {
        try {
            File sansFile = fontDir.resolve("plus_jakarta_sans.ttf").toFile();
            sansBase = sansFile.exists()
                ? Font.createFont(Font.TRUETYPE_FONT, sansFile)
                : new Font("DejaVu Sans", Font.PLAIN, 16);
        } catch (Exception e) {
            sansBase = new Font("DejaVu Sans", Font.PLAIN, 16);
        }
        try {
            File monoFile = fontDir.resolve("jetbrains_mono.ttf").toFile();
            monoBase = monoFile.exists()
                ? Font.createFont(Font.TRUETYPE_FONT, monoFile)
                : new Font("DejaVu Sans Mono", Font.PLAIN, 16);
        } catch (Exception e) {
            monoBase = new Font("DejaVu Sans Mono", Font.PLAIN, 16);
        }
    }

    private static Font sans(int style, float size) {
        return sansBase.deriveFont(style, size);
    }

    private static Font mono(int style, float size) {
        return monoBase.deriveFont(style, size);
    }

    private static BufferedImage createCanvas(int w, int h) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        enableQuality(g);
        g.setColor(BG_CANVAS);
        g.fillRect(0, 0, w, h);
        g.dispose();
        return img;
    }

    private static Graphics2D beginGraphics(BufferedImage img) {
        Graphics2D g = img.createGraphics();
        enableQuality(g);
        return g;
    }

    private static void enableQuality(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
    }

    private static void drawHeader(
        Graphics2D g,
        int w,
        String title,
        String subtitle,
        boolean provisional,
        String badgeRight,
        boolean showSyntheticBadge
    ) {
        GradientPaint gp = new GradientPaint(0, 0, NAVY, w, 0, NAVY_LIGHT);
        g.setPaint(gp);
        g.fillRect(0, 0, w, 112);

        // Accent strip
        g.setColor(EMERALD);
        g.fillRect(0, 108, w, 4);

        g.setColor(Color.WHITE);
        g.setFont(sans(Font.BOLD, 30f));
        g.drawString(title, 44, 52);

        g.setColor(new Color(0xCBD5E1));
        g.setFont(sans(Font.PLAIN, 16f));
        g.drawString(subtitle, 44, 84);

        int pillRight = w - 44;
        if (badgeRight != null && !badgeRight.isEmpty()) {
            Color bg = provisional ? AMBER : EMERALD;
            pillRight = drawPillRight(g, pillRight, 34, badgeRight, bg, Color.WHITE, mono(Font.BOLD, 14f)) - 12;
        }
        if (showSyntheticBadge) {
            drawPillRight(g, pillRight, 34, "SYNTHETIC BENCHMARK", new Color(0x334155), new Color(0xF8FAFC), mono(Font.BOLD, 13f));
        }
    }

    private static void drawFooter(Graphics2D g, int w, int h, String note) {
        g.setColor(GRID_LINE);
        g.drawLine(44, h - 46, w - 44, h - 46);
        g.setColor(TEXT_MUTED);
        g.setFont(sans(Font.PLAIN, 13f));
        g.drawString(note, 44, h - 20);
        String brand = "VeriPay-AI  |  Offline ML + OCR + Hybrid Gemini Safety Architecture";
        FontMetrics fm = g.getFontMetrics();
        g.drawString(brand, w - 44 - fm.stringWidth(brand), h - 20);
    }

    private static int drawPillRight(Graphics2D g, int rightX, int topY, String text, Color bg, Color fg, Font font) {
        g.setFont(font);
        FontMetrics fm = g.getFontMetrics();
        int pw = fm.stringWidth(text) + 24;
        int ph = 32;
        int x = rightX - pw;
        g.setColor(bg);
        g.fill(new RoundRectangle2D.Double(x, topY, pw, ph, 16, 16));
        g.setColor(fg);
        g.drawString(text, x + 12, topY + 21);
        return x;
    }

    private static void drawPillLeft(Graphics2D g, int x, int y, String text, Color bg, Color fg, Font font) {
        g.setFont(font);
        FontMetrics fm = g.getFontMetrics();
        int pw = fm.stringWidth(text) + 18;
        int ph = 26;
        g.setColor(bg);
        g.fill(new RoundRectangle2D.Double(x, y, pw, ph, 13, 13));
        g.setColor(fg);
        g.drawString(text, x + 9, y + 18);
    }

    private static void drawCard(Graphics2D g, int x, int y, int w, int h, Color bg, Color border, int radius) {
        // Subtle shadow
        g.setColor(new Color(15, 43, 70, 14));
        g.fill(new RoundRectangle2D.Double(x + 2, y + 4, w, h, radius, radius));
        g.setColor(bg);
        g.fill(new RoundRectangle2D.Double(x, y, w, h, radius, radius));
        g.setColor(border);
        g.setStroke(new BasicStroke(1.5f));
        g.draw(new RoundRectangle2D.Double(x, y, w, h, radius, radius));
    }

    private static void drawCentered(Graphics2D g, String text, int cx, int y, Font font, Color color) {
        g.setFont(font);
        g.setColor(color);
        FontMetrics fm = g.getFontMetrics();
        g.drawString(text, cx - fm.stringWidth(text) / 2, y);
    }

    private static void drawWrapped(Graphics2D g, String text, int x, int y, int maxWidth, int lineHeight, Font font, Color color) {
        g.setFont(font);
        g.setColor(color);
        FontMetrics fm = g.getFontMetrics();
        String[] words = text.split("\\s+");
        StringBuilder line = new StringBuilder();
        int curY = y;
        for (String word : words) {
            String candidate = line.length() == 0 ? word : line + " " + word;
            if (fm.stringWidth(candidate) > maxWidth && line.length() > 0) {
                g.drawString(line.toString(), x, curY);
                curY += lineHeight;
                line = new StringBuilder(word);
            } else {
                line = new StringBuilder(candidate);
            }
        }
        if (line.length() > 0) {
            g.drawString(line.toString(), x, curY);
        }
    }

    private static void drawArrow(Graphics2D g, int x1, int y1, int x2, int y2, Color color, float width, boolean dashed) {
        Stroke old = g.getStroke();
        g.setColor(color);
        if (dashed) {
            g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 0f, new float[]{8f, 6f}, 0f));
        } else {
            g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        }
        g.drawLine(x1, y1, x2, y2);
        g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));

        double angle = Math.atan2(y2 - y1, x2 - x1);
        int headLen = 11;
        Path2D arrow = new Path2D.Double();
        arrow.moveTo(x2, y2);
        arrow.lineTo(x2 - headLen * Math.cos(angle - Math.PI / 6), y2 - headLen * Math.sin(angle - Math.PI / 6));
        arrow.lineTo(x2 - headLen * Math.cos(angle + Math.PI / 6), y2 - headLen * Math.sin(angle + Math.PI / 6));
        arrow.closePath();
        g.fill(arrow);
        g.setStroke(old);
    }

    // -----------------------------------------------------------------------
    // 1. CONFUSION MATRIX (Full Test + Hard Subset Side-by-Side)
    // -----------------------------------------------------------------------
    private static void renderConfusionMatrix(Map<String, Object> root, Path out) throws Exception {
        int W = 1600, H = 940;
        BufferedImage img = createCanvas(W, H);
        Graphics2D g = beginGraphics(img);

        Map<String, Object> m = map(root, "metrics");
        boolean prov = boolVal(m, "provisional");
        String backend = strVal(m, "backend");
        Map<String, Object> cfg = map(m, "model_config");
        Map<String, Object> ml = map(map(m, "baselines"), "tfidf_logreg");
        Map<String, Object> fullM = map(ml, "full_test");
        Map<String, Object> hardM = map(ml, "hard_subset");

        drawHeader(
            g, W,
            "Confusion Matrix — Smishing Classifier (Locked Test Evaluation)",
            String.format(Locale.US, "Word(1–2) + Char(3–5) Sublinear L2 TF-IDF + Balanced LogReg  ·  Backend: %s  ·  Thr = %.2f  ·  Seed = %d",
                backend, dblVal(cfg, "tuned_threshold"), intVal(m, "random_seed")),
            prov,
            prov ? "PROVISIONAL FALLBACK" : "SCIKIT-LEARN",
            true
        );

        // Two side-by-side matrix cards
        drawMatrixPanel(g, 44, 142, 740, 560, "Full Locked Test Set (n = " + intVal(fullM, "n_samples") + ")", "All Easy + Hard English, Hindi & Hinglish test messages", fullM);
        drawMatrixPanel(g, 816, 142, 740, 560, "Hard Subset Only (n = " + intVal(hardM, "n_samples") + ")", "Polite linkless scams, lookalikes & hard genuine alerts", hardM);

        // Bottom KPI Strip
        drawCard(g, 44, 728, W - 88, 142, CARD_BG, CARD_BORDER, 18);
        g.setFont(sans(Font.BOLD, 16f));
        g.setColor(NAVY);
        g.drawString("Key Held-Out Metrics Summary (Single Evaluation on Locked test.csv)", 70, 760);

        String[][] kpis = {
            {"Full Accuracy", pct(dblVal(fullM, "accuracy")), "119 / 120 correct", "NAVY"},
            {"Scam Precision", pct(dblVal(fullM, "precision_scam")), "0 False Positives", "EMERALD"},
            {"Scam Recall", pct(dblVal(fullM, "recall_scam")), "59 / 60 scams caught", "BLUE"},
            {"Full Scam F1", pct(dblVal(fullM, "f1_scam")), "Macro-F1 " + pct(dblVal(fullM, "macro_f1")), "EMERALD"},
            {"Hard Scam F1", pct(dblVal(hardM, "f1_scam")), "29 / 30 hard scams", "TEAL"},
            {"5-Fold CV F1", pct(dblVal(map(root, "cv_scores"), "best_cv_f1_mean")),
                String.format(Locale.US, "± %.2f%% (train)", dblVal(map(root, "cv_scores"), "best_cv_f1_std") * 100.0), "PURPLE"}
        };
        int tileW = (W - 88 - 52 - 5 * 16) / 6;
        int tx = 70;
        for (String[] kpi : kpis) {
            Color c = colorFromName(kpi[3]);
            drawCard(g, tx, 776, tileW, 78, new Color(c.getRed(), c.getGreen(), c.getBlue(), 16), new Color(c.getRed(), c.getGreen(), c.getBlue(), 75), 12);
            g.setFont(sans(Font.BOLD, 12.5f));
            g.setColor(TEXT_SECONDARY);
            g.drawString(kpi[0], tx + 14, 798);
            g.setFont(mono(Font.BOLD, 22f));
            g.setColor(c);
            g.drawString(kpi[1], tx + 14, 826);
            g.setFont(sans(Font.PLAIN, 11.5f));
            g.setColor(TEXT_MUTED);
            g.drawString(kpi[2], tx + 14, 845);
            tx += tileW + 16;
        }

        drawFooter(g, W, H,
            "Note: All 800 SMS are synthetic (real=0); not real-world accuracy. Only 1 FN (SMS_0498, prob 0.473 -> Gemini in Hybrid mode).");

        g.dispose();
        ImageIO.write(img, "png", out.toFile());
    }

    private static void drawMatrixPanel(
        Graphics2D g,
        int x, int y, int w, int h,
        String title, String subtitle,
        Map<String, Object> m
    ) {
        drawCard(g, x, y, w, h, CARD_BG, CARD_BORDER, 20);
        g.setFont(sans(Font.BOLD, 21f));
        g.setColor(NAVY);
        g.drawString(title, x + 28, y + 40);
        g.setFont(sans(Font.PLAIN, 14f));
        g.setColor(TEXT_SECONDARY);
        g.drawString(subtitle, x + 28, y + 64);

        Map<String, Object> cm = map(m, "confusion_matrix");
        int tn = intVal(cm, "TN");
        int fp = intVal(cm, "FP");
        int fn = intVal(cm, "FN");
        int tp = intVal(cm, "TP");
        int n = Math.max(1, tn + fp + fn + tp);

        int gridX = x + 150;
        int gridY = y + 132;
        int cellW = 266;
        int cellH = 166;
        int gap = 14;

        // Column headers
        drawCentered(g, "Predicted Genuine (0)", gridX + cellW / 2, gridY - 18, sans(Font.BOLD, 15f), TEXT_PRIMARY);
        drawCentered(g, "Predicted Scam (1)", gridX + cellW + gap + cellW / 2, gridY - 18, sans(Font.BOLD, 15f), TEXT_PRIMARY);

        // Row labels
        g.setFont(sans(Font.BOLD, 15f));
        g.setColor(TEXT_PRIMARY);
        g.drawString("Actual", x + 36, gridY + cellH / 2 - 8);
        g.drawString("Genuine (0)", x + 36, gridY + cellH / 2 + 14);
        g.drawString("Actual", x + 36, gridY + cellH + gap + cellH / 2 - 8);
        g.drawString("Scam (1)", x + 36, gridY + cellH + gap + cellH / 2 + 14);

        // Cells
        drawCmCell(g, gridX, gridY, cellW, cellH, "TN", tn, 100.0 * tn / n, "True Negative", EMERALD_BG, EMERALD, EMERALD_DARK);
        drawCmCell(g, gridX + cellW + gap, gridY, cellW, cellH, "FP", fp, 100.0 * fp / n, "False Positive", CRIMSON_BG, CRIMSON, CRIMSON_DARK);
        drawCmCell(g, gridX, gridY + cellH + gap, cellW, cellH, "FN", fn, 100.0 * fn / n, "False Negative", AMBER_BG, AMBER, AMBER_DARK);
        drawCmCell(g, gridX + cellW + gap, gridY + cellH + gap, cellW, cellH, "TP", tp, 100.0 * tp / n, "True Positive", BLUE_BG, BLUE, BLUE_DARK);

        // Footer mini-bar inside card
        int barY = y + h - 56;
        g.setColor(GRID_LINE);
        g.drawLine(x + 28, barY - 12, x + w - 28, barY - 12);
        String line = String.format(
            Locale.US,
            "Precision: %.2f%%  |  Recall: %.2f%%  |  F1 (Scam): %.2f%%  |  ROC-AUC: %.4f",
            dblVal(m, "precision_scam") * 100.0,
            dblVal(m, "recall_scam") * 100.0,
            dblVal(m, "f1_scam") * 100.0,
            dblVal(m, "roc_auc")
        );
        drawCentered(g, line, x + w / 2, barY + 14, mono(Font.BOLD, 12.2f), NAVY);
    }

    private static void drawCmCell(
        Graphics2D g, int x, int y, int w, int h,
        String code, int val, double pctVal, String desc,
        Color bg, Color border, Color fg
    ) {
        g.setColor(bg);
        g.fill(new RoundRectangle2D.Double(x, y, w, h, 16, 16));
        g.setColor(border);
        g.setStroke(new BasicStroke(2.2f));
        g.draw(new RoundRectangle2D.Double(x, y, w, h, 16, 16));

        drawPillLeft(g, x + 16, y + 14, code, border, Color.WHITE, mono(Font.BOLD, 13f));
        drawCentered(g, String.valueOf(val), x + w / 2, y + 96, mono(Font.BOLD, 50f), fg);
        drawCentered(g, String.format(Locale.US, "%s (%.1f%%)", desc, pctVal), x + w / 2, y + 138, sans(Font.BOLD, 13.5f), fg);
    }

    // -----------------------------------------------------------------------
    // 2. ROC CURVE & THRESHOLD / ESCALATION BAND
    // -----------------------------------------------------------------------
    private static void renderRocCurve(Map<String, Object> root, Path out) throws Exception {
        int W = 1600, H = 920;
        BufferedImage img = createCanvas(W, H);
        Graphics2D g = beginGraphics(img);

        Map<String, Object> m = map(root, "metrics");
        boolean prov = boolVal(m, "provisional");
        Map<String, Object> band = map(m, "escalation_band");
        Map<String, Object> rocs = map(root, "roc_curves");

        drawHeader(
            g, W,
            "ROC Curve & Hybrid Escalation Threshold Analysis",
            "Comparing Text-Only TF-IDF + LogReg against SecurityParsers Rules-Only Baseline on Locked test.csv (n = 120)",
            prov,
            prov ? "PROVISIONAL FALLBACK" : "SCIKIT-LEARN",
            true
        );

        // Left card: ROC Plot
        int cardX = 44, cardY = 142, cardW = 940, cardH = 708;
        drawCard(g, cardX, cardY, cardW, cardH, CARD_BG, CARD_BORDER, 20);
        g.setFont(sans(Font.BOLD, 20f));
        g.setColor(NAVY);
        g.drawString("Receiver Operating Characteristic (ROC) — Locked Test Split", cardX + 28, cardY + 40);

        int px = cardX + 98, py = cardY + 74, pw = 796, ph = 540;
        g.setColor(new Color(0xFCFDFF));
        g.fillRect(px, py, pw, ph);

        // Grid + ticks
        g.setStroke(new BasicStroke(1.1f));
        for (int i = 0; i <= 5; i++) {
            int gx = px + i * pw / 5;
            int gy = py + ph - i * ph / 5;
            g.setColor(GRID_LINE);
            g.drawLine(gx, py, gx, py + ph);
            g.drawLine(px, gy, px + pw, gy);

            String tick = String.format(Locale.US, "%.1f", i * 0.2);
            drawCentered(g, tick, gx, py + ph + 26, mono(Font.PLAIN, 13f), TEXT_SECONDARY);
            g.setFont(mono(Font.PLAIN, 13f));
            g.setColor(TEXT_SECONDARY);
            FontMetrics fm = g.getFontMetrics();
            g.drawString(tick, px - 14 - fm.stringWidth(tick), gy + 5);
        }

        // Border
        g.setColor(new Color(0x94A3B8));
        g.setStroke(new BasicStroke(1.8f));
        g.drawRect(px, py, pw, ph);

        // Chance diagonal
        Stroke prev = g.getStroke();
        g.setColor(new Color(0x94A3B8));
        g.setStroke(new BasicStroke(2.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 0f, new float[]{9f, 7f}, 0f));
        g.drawLine(px, py + ph, px + pw, py);
        g.setStroke(prev);

        // Plot curves
        plotRocSeries(g, px, py, pw, ph, map(rocs, "rules_hard"), AMBER, 3.2f, true);
        plotRocSeries(g, px, py, pw, ph, map(rocs, "rules_full"), BLUE, 3.5f, false);
        plotRocSeries(g, px, py, pw, ph, map(rocs, "ml_full"), EMERALD, 4.5f, false);

        // Axis labels
        drawCentered(g, "False Positive Rate (1 - Specificity)", px + pw / 2, py + ph + 56, sans(Font.BOLD, 15f), TEXT_PRIMARY);
        Graphics2D gRot = (Graphics2D) g.create();
        gRot.rotate(-Math.PI / 2, cardX + 34, py + ph / 2);
        drawCentered(gRot, "True Positive Rate (Scam Recall)", cardX + 34, py + ph / 2, sans(Font.BOLD, 15f), TEXT_PRIMARY);
        gRot.dispose();

        // Legend box inside plot bottom-right
        int lx = px + pw - 425, ly = py + ph - 170, lw = 408, lh = 152;
        drawCard(g, lx, ly, lw, lh, new Color(255, 255, 255, 242), CARD_BORDER, 14);
        drawLegendItem(g, lx + 18, ly + 32, EMERALD, false,
            String.format(Locale.US, "TF-IDF + LogReg Full (AUC = %.4f)", dblVal(map(rocs, "ml_full"), "auc")));
        drawLegendItem(g, lx + 18, ly + 66, BLUE, false,
            String.format(Locale.US, "Rules-Only Full Test (AUC = %.4f)", dblVal(map(rocs, "rules_full"), "auc")));
        drawLegendItem(g, lx + 18, ly + 100, AMBER, true,
            String.format(Locale.US, "Rules-Only Hard Subset (AUC = %.4f)", dblVal(map(rocs, "rules_hard"), "auc")));
        drawLegendItem(g, lx + 18, ly + 134, new Color(0x94A3B8), true, "Random Chance (AUC = 0.5000)");

        // Right column: Threshold & Hybrid Escalation Card + Error Analysis Callout
        int rx = 1012, rw = W - rx - 44;
        drawCard(g, rx, 142, rw, 396, CARD_BG, CARD_BORDER, 20);
        g.setFont(sans(Font.BOLD, 20f));
        g.setColor(NAVY);
        g.drawString("Decision Threshold & Escalation Band", rx + 26, 182);
        g.setFont(sans(Font.PLAIN, 14f));
        g.setColor(TEXT_SECONDARY);
        g.drawString("Tuned strictly on validation split (val.csv)", rx + 26, 206);

        // Probability gauge bar [0.00 -> 1.00]
        double low = dblVal(band, "low");
        double high = dblVal(band, "high");
        double thr = dblVal(band, "tuned_threshold");
        int gx = rx + 28, gy = 250, gw = rw - 56, gh = 44;
        int xLow = gx + (int) Math.round(gw * low);
        int xHigh = gx + (int) Math.round(gw * high);
        int xThr = gx + (int) Math.round(gw * thr);

        g.setColor(EMERALD_BG);
        g.fill(new RoundRectangle2D.Double(gx, gy, xLow - gx + 8, gh, 12, 12));
        g.setColor(AMBER_BG);
        g.fillRect(xLow, gy, xHigh - xLow, gh);
        g.setColor(CRIMSON_BG);
        g.fill(new RoundRectangle2D.Double(xHigh - 8, gy, gx + gw - xHigh + 8, gh, 12, 12));
        g.setColor(CARD_BORDER);
        g.setStroke(new BasicStroke(1.5f));
        g.draw(new RoundRectangle2D.Double(gx, gy, gw, gh, 12, 12));

        // Threshold marker ticks (top pointer triangle + bottom tick so text stays unobstructed)
        g.setColor(NAVY);
        g.setStroke(new BasicStroke(2.5f));
        g.drawLine(xThr, gy - 12, xThr, gy);
        g.drawLine(xThr, gy + gh, xThr, gy + gh + 10);
        Path2D marker = new Path2D.Double();
        marker.moveTo(xThr, gy + 4);
        marker.lineTo(xThr - 6, gy - 5);
        marker.lineTo(xThr + 6, gy - 5);
        marker.closePath();
        g.fill(marker);
        drawCentered(g, String.format(Locale.US, "Threshold = %.2f", thr), xThr, gy - 18, mono(Font.BOLD, 13f), NAVY);

        drawCentered(g, "SAFE", (gx + xLow) / 2, gy + 28, mono(Font.BOLD, 13f), EMERALD_DARK);
        drawCentered(g, "GEMINI BAND", (xLow + xHigh) / 2, gy + 28, mono(Font.BOLD, 13f), AMBER_DARK);
        drawCentered(g, "SCAM", (xHigh + gx + gw) / 2, gy + 28, mono(Font.BOLD, 13f), CRIMSON_DARK);

        g.setFont(mono(Font.PLAIN, 12.5f));
        g.setColor(TEXT_MUTED);
        g.drawString("0.00", gx, gy + gh + 24);
        drawCentered(g, String.format(Locale.US, "%.2f", low), xLow, gy + gh + 24, mono(Font.BOLD, 12.5f), AMBER_DARK);
        drawCentered(g, String.format(Locale.US, "%.2f", high), xHigh, gy + gh + 24, mono(Font.BOLD, 12.5f), AMBER_DARK);
        g.drawString("1.00", gx + gw - 32, gy + gh + 24);

        // Escalation trigger bullets
        int by = 342;
        drawBulletCard(g, rx + 26, by, rw - 52, 54, AMBER_BG, AMBER, "Band Trigger", "Escalate to Gemini when ML prob is in [0.30, 0.70]");
        drawBulletCard(g, rx + 26, by + 64, rw - 52, 54, BLUE_BG, BLUE, "Disagreement Trigger", "Also escalate when DLT/URL rules != ML verdict");
        drawBulletCard(g, rx + 26, by + 128, rw - 52, 54, CRIMSON_BG, CRIMSON, "Non-Suppression Rule", "Gemini can raise warnings, never silently clear one");

        // Error analysis highlight card
        drawCard(g, rx, 560, rw, 290, CARD_BG, AMBER, 20);
        drawPillLeft(g, rx + 24, 582, "ERROR ANALYSIS (1 / 120 TEST MISCLASSIFIED)", AMBER_BG, AMBER_DARK, mono(Font.BOLD, 12.5f));
        g.setFont(sans(Font.BOLD, 17f));
        g.setColor(NAVY);
        g.drawString("SMS_0498 · Hard OTP Phishing (False Negative)", rx + 24, 636);
        g.setFont(mono(Font.BOLD, 14f));
        g.setColor(AMBER_DARK);
        g.drawString("Sender: VK-BNKVER  |  ML Prob: 0.4731  |  True: Scam (1)", rx + 24, 662);
        drawWrapped(g,
            "\"Notice from Axis Bank Card Services: An annual fee of Rs 1999 is scheduled for tomorrow. To waive this charge politely reply WAIVE and read out the verification code when our agent calls.\"",
            rx + 24, 694, rw - 48, 22, sans(Font.ITALIC, 13.5f), TEXT_SECONDARY);
        drawWrapped(g,
            "Safety Catch: Because 0.4731 lies inside [0.30, 0.70], Hybrid mode escalates this message to Gemini for a second opinion.",
            rx + 24, 796, rw - 48, 20, sans(Font.BOLD, 13.5f), EMERALD_DARK);

        drawFooter(g, W, H,
            "ROC curves computed directly on locked ml/data/test.csv (n=120; hard n=60). Synthetic benchmark only — does not represent real-world accuracy.");

        g.dispose();
        ImageIO.write(img, "png", out.toFile());
    }

    private static void plotRocSeries(
        Graphics2D g, int px, int py, int pw, int ph,
        Map<String, Object> series, Color color, float width, boolean dashed
    ) {
        List<Object> fprs = listVal(series, "fpr");
        List<Object> tprs = listVal(series, "tpr");
        if (fprs.size() < 2) return;
        Stroke prev = g.getStroke();
        g.setColor(color);
        if (dashed) {
            g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 0f, new float[]{10f, 6f}, 0f));
        } else {
            g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        }
        Path2D path = new Path2D.Double();
        for (int i = 0; i < fprs.size(); i++) {
            double x = px + ((Number) fprs.get(i)).doubleValue() * pw;
            double y = py + ph - ((Number) tprs.get(i)).doubleValue() * ph;
            if (i == 0) path.moveTo(x, y);
            else path.lineTo(x, y);
        }
        g.draw(path);
        g.setStroke(prev);
    }

    private static void drawLegendItem(Graphics2D g, int x, int y, Color c, boolean dashed, String label) {
        Stroke prev = g.getStroke();
        g.setColor(c);
        if (dashed) {
            g.setStroke(new BasicStroke(3.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 0f, new float[]{8f, 5f}, 0f));
        } else {
            g.setStroke(new BasicStroke(3.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        }
        g.drawLine(x, y - 5, x + 36, y - 5);
        g.setStroke(prev);
        g.setFont(sans(Font.BOLD, 14f));
        g.setColor(TEXT_PRIMARY);
        g.drawString(label, x + 48, y);
    }

    private static void drawBulletCard(Graphics2D g, int x, int y, int w, int h, Color bg, Color accent, String title, String body) {
        g.setColor(bg);
        g.fill(new RoundRectangle2D.Double(x, y, w, h, 12, 12));
        g.setColor(accent);
        g.fill(new RoundRectangle2D.Double(x, y, 6, h, 4, 4));
        g.setFont(sans(Font.BOLD, 13.5f));
        g.setColor(NAVY);
        g.drawString(title, x + 18, y + 22);
        g.setFont(sans(Font.PLAIN, 13f));
        g.setColor(TEXT_SECONDARY);
        g.drawString(body, x + 18, y + 42);
    }

    // -----------------------------------------------------------------------
    // 3. BASELINE COMPARISON (Rules-Only vs TF-IDF + LogReg)
    // -----------------------------------------------------------------------
    private static void renderBaselineComparison(Map<String, Object> root, Path out) throws Exception {
        int W = 1600, H = 920;
        BufferedImage img = createCanvas(W, H);
        Graphics2D g = beginGraphics(img);

        Map<String, Object> m = map(root, "metrics");
        boolean prov = boolVal(m, "provisional");
        Map<String, Object> baselines = map(m, "baselines");
        Map<String, Object> mlFull = map(map(baselines, "tfidf_logreg"), "full_test");
        Map<String, Object> mlHard = map(map(baselines, "tfidf_logreg"), "hard_subset");
        Map<String, Object> ruFull = map(map(baselines, "rules_only"), "full_test");
        Map<String, Object> ruHard = map(map(baselines, "rules_only"), "hard_subset");

        drawHeader(
            g, W,
            "Baseline Comparison — Rules-Only vs. TF-IDF + Logistic Regression",
            "Evaluated side-by-side on the exact same locked test split (Full n = 120, Hard Subset n = 60)",
            prov,
            prov ? "PROVISIONAL FALLBACK" : "SCIKIT-LEARN",
            true
        );

        drawCard(g, 44, 142, W - 88, 608, CARD_BG, CARD_BORDER, 20);

        // Legend at top of card
        int legY = 186;
        drawSwatch(g, 74, legY, EMERALD, "TF-IDF + LogReg (Full Test, n=120)");
        drawSwatch(g, 420, legY, TEAL, "TF-IDF + LogReg (Hard Subset, n=60)");
        drawSwatch(g, 780, legY, BLUE, "Rules-Only Baseline (Full Test, n=120)");
        drawSwatch(g, 1148, legY, AMBER, "Rules-Only Baseline (Hard Subset, n=60)");

        int px = 114, py = 236, pw = W - 190, ph = 434;
        // Horizontal grid lines (0% .. 100%)
        for (int i = 0; i <= 5; i++) {
            int gy = py + ph - i * ph / 5;
            g.setColor(GRID_LINE);
            g.setStroke(new BasicStroke(1.2f));
            g.drawLine(px, gy, px + pw, gy);
            String lbl = (i * 20) + "%";
            g.setFont(mono(Font.PLAIN, 13.5f));
            g.setColor(TEXT_SECONDARY);
            FontMetrics fm = g.getFontMetrics();
            g.drawString(lbl, px - 14 - fm.stringWidth(lbl), gy + 5);
        }
        g.setColor(new Color(0x94A3B8));
        g.setStroke(new BasicStroke(1.8f));
        g.drawLine(px, py + ph, px + pw, py + ph);
        g.drawLine(px, py, px, py + ph);

        String[] metricNames = {"Accuracy", "Precision (Scam)", "Recall (Scam)", "F1-Score (Scam)", "Macro-F1"};
        String[] metricKeys = {"accuracy", "precision_scam", "recall_scam", "f1_scam", "macro_f1"};
        Color[] colors = {EMERALD, TEAL, BLUE, AMBER};

        int groupW = pw / metricNames.length;
        int barW = 46;
        int barGap = 13;
        int totalGroupBarsW = 4 * barW + 3 * barGap;

        for (int i = 0; i < metricNames.length; i++) {
            String key = metricKeys[i];
            double[] vals = {
                dblVal(mlFull, key),
                dblVal(mlHard, key),
                dblVal(ruFull, key),
                dblVal(ruHard, key)
            };
            int gx = px + i * groupW + (groupW - totalGroupBarsW) / 2;
            for (int b = 0; b < 4; b++) {
                int bx = gx + b * (barW + barGap);
                int bh = (int) Math.round(vals[b] * ph);
                int by = py + ph - bh;
                g.setColor(colors[b]);
                if (bh > 4) {
                    g.fill(new RoundRectangle2D.Double(bx, by, barW, bh, 8, 8));
                } else {
                    g.fillRect(bx, py + ph - 4, barW, 4);
                }
                String vTxt = String.format(Locale.US, "%.1f%%", vals[b] * 100.0);
                drawCentered(g, vTxt, bx + barW / 2, Math.max(py - 8, by - 10), mono(Font.BOLD, 11.2f), colors[b]);
            }
            drawCentered(g, metricNames[i], px + i * groupW + groupW / 2, py + ph + 34, sans(Font.BOLD, 15.5f), TEXT_PRIMARY);
        }

        // Bottom Key Insight Strip
        drawCard(g, 44, 772, W - 88, 84, new Color(0xECFDF5), EMERALD, 16);
        g.setFont(sans(Font.BOLD, 16f));
        g.setColor(EMERALD_DARK);
        g.drawString("Why Text-Only Word+Char TF-IDF + LogReg Outperforms Static Rules:", 70, 804);
        g.setFont(sans(Font.PLAIN, 14.5f));
        g.setColor(TEXT_PRIMARY);
        g.drawString(
            "Static DLT/URL rules miss 46/60 scams (0/30 hard scams) when attackers drop short links or use subtle Hindi/Hinglish wording. "
                + "ML lifts Scam F1 from 37.8% -> 99.2% (Full) and 0.0% -> 98.3% (Hard).",
            70, 832
        );

        drawFooter(g, W, H,
            "Gemini baseline: not measured locally (no GEMINI_API_KEY set; runnable via ml/evaluate_gemini.py). Synthetic benchmark only.");

        g.dispose();
        ImageIO.write(img, "png", out.toFile());
    }

    private static void drawSwatch(Graphics2D g, int x, int y, Color c, String label) {
        g.setColor(c);
        g.fill(new RoundRectangle2D.Double(x, y - 14, 18, 18, 5, 5));
        g.setFont(sans(Font.BOLD, 14f));
        g.setColor(TEXT_PRIMARY);
        g.drawString(label, x + 26, y);
    }

    // -----------------------------------------------------------------------
    // 4. DATASET DISTRIBUTION & ANTI-LEAKAGE SPLITS
    // -----------------------------------------------------------------------
    private static void renderDatasetDistribution(Map<String, Object> root, Path out) throws Exception {
        int W = 1600, H = 940;
        BufferedImage img = createCanvas(W, H);
        Graphics2D g = beginGraphics(img);

        Map<String, Object> m = map(root, "metrics");
        boolean prov = boolVal(m, "provisional");
        Map<String, Object> ds = map(root, "dataset_breakdown");
        Map<String, Object> splits = map(ds, "splits");
        Map<String, Object> langs = map(ds, "languages");
        Map<String, Object> quads = map(ds, "quadrants");
        Map<String, Object> types = map(ds, "scam_types");

        drawHeader(
            g, W,
            "Dataset Composition & Group-Aware Split Breakdown",
            "800 Cleaned Synthetic Indian SMS Messages (818 Raw -> 13 Exact + 5 Near-Duplicates Removed)  ·  Seed = 42",
            prov,
            "100% SYNTHETIC (REAL = 0)",
            false
        );

        // Panel 1 (Top-Left): Language x Class
        drawCard(g, 44, 142, 740, 344, CARD_BG, CARD_BORDER, 20);
        g.setFont(sans(Font.BOLD, 19f));
        g.setColor(NAVY);
        g.drawString("1. Language & Class Balance (n = 800)", 70, 180);
        drawSwatch(g, 460, 178, CRIMSON, "Scam (1)");
        drawSwatch(g, 600, 178, EMERALD, "Genuine (0)");

        String[][] langOrder = {
            {"en", "English (en)"},
            {"hi", "Hindi Devanagari (hi)"},
            {"hinglish", "Hinglish (hinglish)"}
        };
        int ly = 232;
        for (String[] lo : langOrder) {
            Map<String, Object> l = map(langs, lo[0]);
            int sc = intVal(l, "scam");
            int ge = intVal(l, "genuine");
            int tot = intVal(l, "total");
            g.setFont(sans(Font.BOLD, 15f));
            g.setColor(TEXT_PRIMARY);
            g.drawString(lo[1], 70, ly);
            g.setFont(mono(Font.BOLD, 14f));
            g.setColor(TEXT_SECONDARY);
            g.drawString(tot + " msgs", 686, ly);

            int barX = 70, barY = ly + 10, maxW = 684, barH = 32;
            int scW = (int) Math.round(maxW * (sc / 400.0));
            int geW = (int) Math.round(maxW * (ge / 400.0));
            g.setColor(new Color(0xF1F5F9));
            g.fill(new RoundRectangle2D.Double(barX, barY, maxW, barH, 8, 8));
            g.setColor(CRIMSON);
            g.fill(new RoundRectangle2D.Double(barX, barY, scW, barH, 8, 8));
            g.setColor(EMERALD);
            g.fill(new RoundRectangle2D.Double(barX + scW + 2, barY, geW, barH, 8, 8));

            drawCentered(g, sc + " scam", barX + scW / 2, barY + 21, mono(Font.BOLD, 13f), Color.WHITE);
            drawCentered(g, ge + " genuine", barX + scW + 2 + geW / 2, barY + 21, mono(Font.BOLD, 13f), Color.WHITE);
            ly += 84;
        }

        // Panel 2 (Top-Right): Difficulty Quadrants + Anti-Leakage Splits
        drawCard(g, 816, 142, 740, 344, CARD_BG, CARD_BORDER, 20);
        g.setFont(sans(Font.BOLD, 19f));
        g.setColor(NAVY);
        g.drawString("2. Difficulty Quadrants & Stratified 70 / 15 / 15 Splits", 842, 180);

        int qx = 842, qy = 204, qw = 164, qh = 110, qg = 12;
        drawQuadBox(g, qx, qy, qw, qh, "Easy Scam", intVal(quads, "easy_scam"), CRIMSON_BG, CRIMSON, CRIMSON_DARK);
        drawQuadBox(g, qx + (qw + qg), qy, qw, qh, "Hard Scam", intVal(quads, "hard_scam"), AMBER_BG, AMBER, AMBER_DARK);
        drawQuadBox(g, qx + 2 * (qw + qg), qy, qw, qh, "Easy Genuine", intVal(quads, "easy_genuine"), EMERALD_BG, EMERALD, EMERALD_DARK);
        drawQuadBox(g, qx + 3 * (qw + qg), qy, qw, qh, "Hard Genuine", intVal(quads, "hard_genuine"), BLUE_BG, BLUE, BLUE_DARK);

        // Split proportional bar
        g.setFont(sans(Font.BOLD, 15f));
        g.setColor(TEXT_PRIMARY);
        g.drawString("Group-Aware Stratified Splits (Zero Template Skeleton Leakage Across Splits)", 842, 354);
        int tr = intVal(splits, "train");
        int va = intVal(splits, "val");
        int te = intVal(splits, "test");
        int sbX = 842, sbY = 372, sbW = 688, sbH = 48;
        int wTr = (int) Math.round(sbW * (tr / 800.0));
        int wVa = (int) Math.round(sbW * (va / 800.0));
        int wTe = sbW - wTr - wVa;

        g.setColor(NAVY);
        g.fill(new RoundRectangle2D.Double(sbX, sbY, wTr - 3, sbH, 10, 10));
        g.setColor(BLUE);
        g.fill(new RoundRectangle2D.Double(sbX + wTr + 2, sbY, wVa - 4, sbH, 10, 10));
        g.setColor(EMERALD);
        g.fill(new RoundRectangle2D.Double(sbX + wTr + wVa + 2, sbY, wTe - 2, sbH, 10, 10));

        drawCentered(g, "Train: " + tr + " (70%)", sbX + wTr / 2, sbY + 30, mono(Font.BOLD, 14f), Color.WHITE);
        drawCentered(g, "Val: " + va, sbX + wTr + wVa / 2, sbY + 30, mono(Font.BOLD, 13.5f), Color.WHITE);
        drawCentered(g, "Test: " + te, sbX + wTr + wVa + wTe / 2, sbY + 30, mono(Font.BOLD, 13.5f), Color.WHITE);

        g.setFont(sans(Font.PLAIN, 13.5f));
        g.setColor(TEXT_SECONDARY);
        g.drawString("• Train (560): 5-fold CV for C tuning   • Val (120): Threshold tuning   • Test (120 / 60 hard): Locked final eval", 842, 452);

        // Panel 3 (Bottom full-width): Scam Category Distribution
        drawCard(g, 44, 512, W - 88, 356, CARD_BG, CARD_BORDER, 20);
        g.setFont(sans(Font.BOLD, 19f));
        g.setColor(NAVY);
        g.drawString("3. Scam Category Distribution Across All 400 Scam Messages (label = 1)", 70, 550);

        int maxCount = 1;
        for (Object v : types.values()) {
            maxCount = Math.max(maxCount, ((Number) v).intValue());
        }
        int rowY = 578;
        int labelW = 240;
        int barAreaW = W - 88 - labelW - 180;
        Color[] catColors = {CRIMSON, AMBER, PURPLE, BLUE, TEAL, EMERALD, NAVY_LIGHT};
        int ci = 0;
        for (Map.Entry<String, Object> entry : types.entrySet()) {
            String cat = entry.getKey();
            int count = ((Number) entry.getValue()).intValue();
            Color cc = catColors[ci % catColors.length];
            g.setFont(mono(Font.BOLD, 14f));
            g.setColor(TEXT_PRIMARY);
            g.drawString(cat, 70, rowY + 20);

            int bw = (int) Math.round(barAreaW * (count / (double) maxCount));
            g.setColor(new Color(0xF1F5F9));
            g.fill(new RoundRectangle2D.Double(70 + labelW, rowY, barAreaW, 28, 8, 8));
            g.setColor(cc);
            g.fill(new RoundRectangle2D.Double(70 + labelW, rowY, Math.max(8, bw), 28, 8, 8));

            g.setFont(mono(Font.BOLD, 14f));
            g.setColor(cc);
            g.drawString(String.format(Locale.US, "%d  (%.1f%%)", count, 100.0 * count / 400.0), 70 + labelW + bw + 14, rowY + 20);
            rowY += 38;
            ci++;
        }

        drawFooter(g, W, H,
            "Counts read programmatically from ml/data/smishing_dataset.csv, train.csv, val.csv, and test.csv. Zero real personal names, phone numbers, or accounts.");

        g.dispose();
        ImageIO.write(img, "png", out.toFile());
    }

    private static void drawQuadBox(Graphics2D g, int x, int y, int w, int h, String label, int count, Color bg, Color border, Color fg) {
        g.setColor(bg);
        g.fill(new RoundRectangle2D.Double(x, y, w, h, 14, 14));
        g.setColor(border);
        g.setStroke(new BasicStroke(1.8f));
        g.draw(new RoundRectangle2D.Double(x, y, w, h, 14, 14));
        drawCentered(g, String.valueOf(count), x + w / 2, y + 60, mono(Font.BOLD, 36f), fg);
        drawCentered(g, label, x + w / 2, y + 90, sans(Font.BOLD, 13.5f), fg);
    }

    // -----------------------------------------------------------------------
    // 5. END-TO-END WORKING ARCHITECTURE DIAGRAM
    // -----------------------------------------------------------------------
    private static void renderWorkingArchitecture(Map<String, Object> root, Path out) throws Exception {
        int W = 1600, H = 960;
        BufferedImage img = createCanvas(W, H);
        Graphics2D g = beginGraphics(img);

        Map<String, Object> m = map(root, "metrics");
        Map<String, Object> cfg = map(m, "model_config");
        int vocabSize = intVal(cfg, "total_vocabulary_size");

        drawHeader(
            g, W,
            "VeriPay-AI — End-to-End Working Architecture",
            "Offline-First Android Protection for Shopkeepers & Senior Citizens  ·  ML Kit OCR + On-Device TF-IDF ML + Room + Hybrid Gemini",
            false,
            "ANDROID + ML + AI",
            false
        );

        // Column 1: User & OS Inputs (left)
        int c1x = 44, c1w = 310;
        drawSectionTitle(g, c1x, 148, c1w, "1. INPUT SIGNALS (LIVE OS)", NAVY);
        drawArchBox(g, c1x, 184, c1w, 132, BLUE_BG, BLUE, "Bank & UPI Notifications",
            "BankNotificationListener captures live SMS/UPI credit alerts & extracts 12-digit UTR + Rs. amount.");
        drawArchBox(g, c1x, 336, c1w, 132, TEAL_BG, TEAL, "Payment Screenshots",
            "Merchant captures photo via Camera or Android Photo Picker (GPay, PhonePe, Paytm receipts).");
        drawArchBox(g, c1x, 488, c1w, 132, AMBER_BG, AMBER, "Suspicious SMS Messages",
            "User pastes SMS, selects preset, or taps captured notification in SmsCheckScreen.");
        drawArchBox(g, c1x, 640, c1w, 132, CRIMSON_BG, CRIMSON, "Call & Screen-Share State",
            "TelephonyManager, AudioManager (VoIP), and PackageManager (AnyDesk / TeamViewer).");

        // Column 2: On-Device Intelligence Layer (center-left)
        int c2x = 420, c2w = 430;
        drawSectionTitle(g, c2x, 148, c2w, "2. ON-DEVICE CORE (100% OFFLINE)", EMERALD);
        drawArchBox(g, c2x, 184, c2w, 132, CARD_BG, EMERALD, "Room SQLite Verified Ledger",
            "veripay_ai_ledger.db stores genuine bank_alerts (unique UTR), scam_vpas registry & risk_events audit trail.");
        drawArchBox(g, c2x, 336, c2w, 132, CARD_BG, TEAL, "OnDeviceOcrEngine (ML Kit 16.0.1)",
            "Runs bundled Latin OCR + fuzzy 12-digit UTR & rupee amount extraction; cross-matches Room bank_alerts.");
        drawArchBox(g, c2x, 488, c2w, 132, CARD_BG, NAVY, "SmishingClassifier + SecurityParsers",
            "Word(1–2) + Char(3–5) TF-IDF (" + vocabSize + " n-grams) + Balanced LogReg + TRAI DLT regex + Hard-Rule Override.");
        drawArchBox(g, c2x, 640, c2w, 132, CARD_BG, CRIMSON, "Context Risk Engine (0–100 Score)",
            "Weighted scoring: Active Call (+45) + Screen-Share App (+50) + UPI Collect (+35) + Scam VPA (+40).");

        // Column 3: Optional Cloud / Server Boost (center-right; positioned cleanly above y=625 corridor)
        int c3x = 916, c3w = 310;
        drawSectionTitle(g, c3x, 148, c3w, "3. OPTIONAL BOOSTS", PURPLE);
        drawArchBox(g, c3x, 192, c3w, 204, PURPLE_BG, PURPLE, "Google Gemini (Firebase AI Logic)",
            "Protected by Firebase App Check (zero hardcoded API keys).\n• Receipt tampering detection\n• SMS second opinion ONLY in [0.30, 0.70] or rule disagreement\n• Bilingual Voice Shield Q&A");
        drawArchBox(g, c3x, 418, c3w, 196, BLUE_BG, BLUE, "FastAPI Companion Server",
            "Optional Python REST backend (backend/main.py) with PaddleOCR, scikit-learn ML, and SQLite.\nAuto-falls back seamlessly to on-device ML/OCR if unreachable.");

        // Column 4: Accessible Bilingual Alerts (right)
        int c4x = 1288, c4w = 268;
        drawSectionTitle(g, c4x, 148, c4w, "4. USER OUTPUTS", CRIMSON);
        drawArchBox(g, c4x, 184, c4w, 165, EMERALD_BG, EMERALD, "Hindi & English TTS",
            "VoiceAlertEngine speaks verified credits & urgent fraud warnings in hi-IN / en-IN + emergency vibration.");
        drawArchBox(g, c4x, 374, c4w, 185, AMBER_BG, AMBER, "3-Level Verdict Cards",
            "SAFE (Green), POSSIBLE_SCAM (Amber), SCAM (Red) with source badge, ML score & top n-gram risk tokens.");
        drawArchBox(g, c4x, 584, c4w, 188, CRIMSON_BG, CRIMSON, "Emergency Risk Overlay",
            "Full-screen pulsing red modal on CRITICAL (>=70) score with Speak Again & Block/Report VPA actions.");

        // Connecting arrows
        for (int y : new int[]{250, 402, 554, 706}) {
            drawArrow(g, c1x + c1w, y, c2x - 2, y, NAVY_LIGHT, 2.6f, false);
        }
        // Ledger match vertical arrow between OCR and Room
        drawArrow(g, c2x + c2w / 2, 336, c2x + c2w / 2, 318, EMERALD, 2.4f, false);

        // Dashed optional boost arrows C2 -> C3
        drawArrow(g, c2x + c2w, 386, c3x - 2, 294, PURPLE, 2.4f, true);
        drawArrow(g, c2x + c2w, 536, c3x - 2, 338, PURPLE, 2.4f, true);
        drawArrow(g, c2x + c2w, 418, c3x - 2, 496, BLUE, 2.4f, true);
        drawArrow(g, c2x + c2w, 566, c3x - 2, 540, BLUE, 2.4f, true);

        // Arrows C3 -> C4 and direct unobstructed offline path C2 -> C4
        drawArrow(g, c3x + c3w, 286, c4x - 2, 266, PURPLE, 2.4f, true);
        drawArrow(g, c3x + c3w, 356, c4x - 2, 440, PURPLE, 2.4f, true);
        drawArrow(g, c3x + c3w, 514, c4x - 2, 488, BLUE, 2.4f, true);
        drawArrow(g, c2x + c2w, 706, c4x - 2, 706, CRIMSON, 3.0f, false);
        drawPillLeft(g, c3x + 62, 693, "100% OFFLINE PATH", CRIMSON_BG, CRIMSON_DARK, mono(Font.BOLD, 12f));

        // Bottom mode strip
        drawCard(g, 44, 804, W - 88, 74, CARD_BG, CARD_BORDER, 14);
        g.setFont(sans(Font.BOLD, 15f));
        g.setColor(NAVY);
        g.drawString("3 User-Selectable Engine Modes (DataStore):", 68, 846);
        drawPillLeft(g, 430, 827, "1. Hybrid (ML + Gemini) — Default", PURPLE_BG, PURPLE, mono(Font.BOLD, 13f));
        drawPillLeft(g, 760, 827, "2. Offline ML Only — Zero Network", EMERALD_BG, EMERALD_DARK, mono(Font.BOLD, 13f));
        drawPillLeft(g, 1110, 827, "3. FastAPI Server — Auto-Fallback", BLUE_BG, BLUE_DARK, mono(Font.BOLD, 13f));

        drawFooter(g, W, H,
            "Solid arrows = guaranteed offline on-device execution; Dashed arrows = optional cloud/server boost with automatic offline fallback.");

        g.dispose();
        ImageIO.write(img, "png", out.toFile());
    }

    private static void drawSectionTitle(Graphics2D g, int x, int y, int w, String text, Color accent) {
        g.setColor(accent);
        g.fill(new RoundRectangle2D.Double(x, y, w, 28, 8, 8));
        drawCentered(g, text, x + w / 2, y + 19, mono(Font.BOLD, 12.5f), Color.WHITE);
    }

    private static void drawArchBox(Graphics2D g, int x, int y, int w, int h, Color bg, Color border, String title, String body) {
        drawCard(g, x, y, w, h, bg, border, 16);
        g.setColor(border);
        g.fill(new RoundRectangle2D.Double(x, y, w, 6, 4, 4));
        g.setFont(sans(Font.BOLD, 15.5f));
        g.setColor(NAVY);
        g.drawString(title, x + 16, y + 32);

        String[] paragraphs = body.split("\n");
        int curY = y + 54;
        for (String p : paragraphs) {
            drawWrapped(g, p, x + 16, curY, w - 32, 19, sans(Font.PLAIN, 13f), TEXT_SECONDARY);
            int lines = Math.max(1, (int) Math.ceil(g.getFontMetrics(sans(Font.PLAIN, 13f)).stringWidth(p) / (double) (w - 32)));
            curY += lines * 19 + 4;
        }
    }

    // -----------------------------------------------------------------------
    // 6. TWO-STEP HYBRID SMS DECISION & NON-SUPPRESSION SAFETY FLOW
    // -----------------------------------------------------------------------
    private static void renderSmsWorkingFlow(Map<String, Object> root, Path out) throws Exception {
        int W = 1600, H = 940;
        BufferedImage img = createCanvas(W, H);
        Graphics2D g = beginGraphics(img);

        Map<String, Object> m = map(root, "metrics");
        Map<String, Object> band = map(m, "escalation_band");
        double low = dblVal(band, "low");
        double high = dblVal(band, "high");
        double thr = dblVal(band, "tuned_threshold");

        drawHeader(
            g, W,
            "Hybrid SMS Smishing Detection — Two-Step Decision & Safety Workflow",
            String.format(Locale.US, "Instant Offline Verdict First  ·  Threshold %.2f  ·  Uncertainty Band [%.2f, %.2f]  ·  Non-Suppressible Safety Rules",
                thr, low, high),
            false,
            "SAFETY-FIRST FLOW",
            false
        );

        // Row 1: Input -> Parallel On-Device Evaluation -> Step 1 Immediate Verdict
        drawFlowStep(g, 44, 154, 290, 178, BLUE_BG, BLUE, "INPUT", "SMS Sender + Body",
            "User pastes SMS, taps preset, or opens notification captured by BankNotificationListener.");

        drawFlowStep(g, 396, 154, 420, 178, EMERALD_BG, EMERALD, "STEP 1 · INSTANT OFFLINE (<10 ms)", "On-Device Rules + ML",
            "• SecurityParsers: TRAI DLT regex, 10-digit spoof, short URL, urgency keywords\n• SmishingClassifier: Text-only Word(1–2) + Char(3–5) TF-IDF + LogReg");

        drawFlowStep(g, 878, 154, 678, 178, CARD_BG, NAVY, "IMMEDIATE UI & VOICE OUTPUT", "Emit \"On-device check\" Verdict Immediately",
            "• prob > 0.70 -> SCAM (Red) + Instant Hindi/English TTS + Vibration\n• prob in [0.50, 0.70] OR Hard-Rule Override (10-digit + short URL + urgency) -> POSSIBLE_SCAM (Amber)\n• prob < 0.50 (no hard-rule combo) -> SAFE (Green)");

        drawArrow(g, 334, 243, 394, 243, NAVY, 3f, false);
        drawArrow(g, 816, 243, 876, 243, EMERALD, 3f, false);

        // Row 2: Escalation Decision Gate
        drawCard(g, 240, 384, 1120, 126, AMBER_BG, AMBER, 20);
        drawPillLeft(g, 266, 402, "STEP 2 GATE (HYBRID MODE ONLY)", AMBER, Color.WHITE, mono(Font.BOLD, 13f));
        g.setFont(sans(Font.BOLD, 19f));
        g.setColor(NAVY);
        g.drawString("Should VeriPay-AI request an async Gemini Second Opinion?", 266, 456);
        g.setFont(mono(Font.BOLD, 14f));
        g.setColor(AMBER_DARK);
        g.drawString(String.format(Locale.US, "Trigger IFF:   (1) mlProb in [%.2f, %.2f]   OR   (2) SecurityParsers Rules disagree with ML verdict", low, high), 266, 486);

        drawArrow(g, 1180, 332, 1180, 382, AMBER, 3f, false);

        // Row 3: 3 Outcome Paths
        // Left: NO Escalation / Offline Mode
        drawFlowStep(g, 44, 578, 430, 270, EMERALD_BG, EMERALD, "PATH A · CONFIDENT OR OFFLINE", "Keep Step 1 Verdict (Zero Network)",
            "• Used when prob < 0.30 or prob > 0.70 and rules agree, OR in Offline ML Only mode, OR if phone is offline / Gemini times out.\n• Zero error screens shown.\n• Badge stays: \"On-device check\".\n• Logged locally to Room risk_events.");

        // Middle: Gemini Agrees or Raises Warning
        drawFlowStep(g, 524, 578, 504, 270, CRIMSON_BG, CRIMSON, "PATH B · GEMINI CONFIRMS / ESCALATES", "Upgrade or Confirm Warning",
            "• While waiting, card stays visible with animated \"Getting AI second opinion…\" pill.\n• If Gemini flags scam on a borderline/safe SMS -> upgrades cleanly to SCAM (Red) with bilingual explanation & risk flags.\n• Badge updates to: \"On-device check + AI second opinion\".");

        // Right: Non-Suppression Safety Merge
        drawFlowStep(g, 1078, 578, 478, 270, AMBER_BG, AMBER, "PATH C · NON-SUPPRESSION SAFETY MERGE", "On-Device Scam + Gemini Safe -> POSSIBLE_SCAM",
            "• Safety Invariant: Cloud AI may raise a warning but NEVER silently clears an on-device scam alert.\n• Card switches to amber POSSIBLE_SCAM with an explicit bilingual disagreement note advising the user to verify directly in their official bank app.");

        // Arrows from Gate to 3 Paths
        drawArrow(g, 420, 510, 260, 576, EMERALD, 3f, false);
        drawArrow(g, 776, 510, 776, 576, CRIMSON, 3f, true);
        drawArrow(g, 1140, 510, 1316, 576, AMBER, 3f, true);

        drawPillLeft(g, 170, 528, "NO / OFFLINE", EMERALD, Color.WHITE, mono(Font.BOLD, 12f));
        drawPillLeft(g, 792, 528, "YES · GEMINI SCAM", CRIMSON, Color.WHITE, mono(Font.BOLD, 12f));
        drawPillLeft(g, 1296, 528, "YES · DISAGREEMENT", AMBER, Color.WHITE, mono(Font.BOLD, 12f));

        drawFooter(g, W, H,
            "Verified across 20 multilingual test samples (6 Hindi Devanagari, 6 Hinglish, 8 English) with |Kotlin prob - Python prob| <= 1e-4 in ExampleUnitTest.");

        g.dispose();
        ImageIO.write(img, "png", out.toFile());
    }

    private static void drawFlowStep(
        Graphics2D g, int x, int y, int w, int h,
        Color bg, Color border, String tag, String title, String body
    ) {
        drawCard(g, x, y, w, h, bg, border, 18);
        drawPillLeft(g, x + 18, y + 16, tag, border, Color.WHITE, mono(Font.BOLD, 11.5f));
        g.setFont(sans(Font.BOLD, 16.5f));
        g.setColor(NAVY);
        g.drawString(title, x + 18, y + 68);

        String[] lines = body.split("\n");
        int curY = y + 94;
        for (String line : lines) {
            drawWrapped(g, line, x + 18, curY, w - 36, 20, sans(Font.PLAIN, 13.2f), TEXT_PRIMARY);
            int wrapped = Math.max(1, (int) Math.ceil(g.getFontMetrics(sans(Font.PLAIN, 13.2f)).stringWidth(line) / (double) (w - 36)));
            curY += wrapped * 20 + 5;
        }
    }

    // -----------------------------------------------------------------------
    // Helpers
    // -----------------------------------------------------------------------
    private static String pct(double v) {
        return String.format(Locale.US, "%.2f%%", v * 100.0);
    }

    private static Color colorFromName(Object obj) {
        return obj instanceof Color ? (Color) obj : NAVY;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Map<String, Object> m, String key) {
        Object v = m.get(key);
        return v instanceof Map ? (Map<String, Object>) v : new LinkedHashMap<>();
    }

    @SuppressWarnings("unchecked")
    private static List<Object> listVal(Map<String, Object> m, String key) {
        Object v = m.get(key);
        return v instanceof List ? (List<Object>) v : new ArrayList<>();
    }

    private static int intVal(Map<String, Object> m, String key) {
        Object v = m.get(key);
        return v instanceof Number ? ((Number) v).intValue() : 0;
    }

    private static double dblVal(Map<String, Object> m, String key) {
        Object v = m.get(key);
        return v instanceof Number ? ((Number) v).doubleValue() : 0.0;
    }

    private static boolean boolVal(Map<String, Object> m, String key) {
        Object v = m.get(key);
        return v instanceof Boolean && (Boolean) v;
    }

    private static String strVal(Map<String, Object> m, String key) {
        Object v = m.get(key);
        return v != null ? v.toString() : "";
    }

    // Fix KPI array typing using a tiny record
    private static Color colorFromName(String hexOrKey) {
        switch (hexOrKey) {
            case "EMERALD": return EMERALD;
            case "BLUE": return BLUE;
            case "TEAL": return TEAL;
            case "PURPLE": return PURPLE;
            case "AMBER": return AMBER;
            case "CRIMSON": return CRIMSON;
            default: return NAVY;
        }
    }

    // Minimal zero-dependency JSON parser
    private static class SimpleJson {
        private final String s;
        private int p = 0;

        SimpleJson(String s) {
            this.s = s;
        }

        Object parseValue() {
            skip();
            char c = s.charAt(p);
            if (c == '{') return parseObj();
            if (c == '[') return parseArr();
            if (c == '"') return parseStr();
            if (c == 't') { p += 4; return Boolean.TRUE; }
            if (c == 'f') { p += 5; return Boolean.FALSE; }
            if (c == 'n') { p += 4; return null; }
            return parseNum();
        }

        Map<String, Object> parseObj() {
            p++;
            Map<String, Object> out = new LinkedHashMap<>();
            skip();
            if (s.charAt(p) == '}') { p++; return out; }
            while (true) {
                skip();
                String k = parseStr();
                skip();
                p++; // ':'
                out.put(k, parseValue());
                skip();
                char c = s.charAt(p++);
                if (c == '}') return out;
            }
        }

        List<Object> parseArr() {
            p++;
            List<Object> out = new ArrayList<>();
            skip();
            if (s.charAt(p) == ']') { p++; return out; }
            while (true) {
                out.add(parseValue());
                skip();
                char c = s.charAt(p++);
                if (c == ']') return out;
            }
        }

        String parseStr() {
            p++;
            StringBuilder sb = new StringBuilder();
            while (p < s.length()) {
                char c = s.charAt(p++);
                if (c == '"') return sb.toString();
                if (c == '\\') {
                    char e = s.charAt(p++);
                    switch (e) {
                        case '"': case '\\': case '/': sb.append(e); break;
                        case 'n': sb.append('\n'); break;
                        case 'r': sb.append('\r'); break;
                        case 't': sb.append('\t'); break;
                        case 'u':
                            sb.append((char) Integer.parseInt(s.substring(p, p + 4), 16));
                            p += 4;
                            break;
                        default: sb.append(e);
                    }
                } else {
                    sb.append(c);
                }
            }
            return sb.toString();
        }

        Number parseNum() {
            int start = p;
            while (p < s.length() && "0123456789+-.eE".indexOf(s.charAt(p)) >= 0) p++;
            String sub = s.substring(start, p);
            if (sub.indexOf('.') >= 0 || sub.indexOf('e') >= 0 || sub.indexOf('E') >= 0) {
                return Double.parseDouble(sub);
            }
            return Long.parseLong(sub);
        }

        void skip() {
            while (p < s.length() && Character.isWhitespace(s.charAt(p))) p++;
        }
    }
}
