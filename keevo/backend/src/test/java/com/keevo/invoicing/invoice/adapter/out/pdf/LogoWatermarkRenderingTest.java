package com.keevo.invoicing.invoice.adapter.out.pdf;

import com.keevo.invoicing.invoice.domain.model.ClientInfo;
import com.keevo.invoicing.invoice.domain.model.CreditNote;
import com.keevo.invoicing.invoice.domain.model.CreditNoteLine;
import com.keevo.invoicing.invoice.domain.model.Invoice;
import com.keevo.invoicing.invoice.domain.model.InvoiceTemplate;
import com.keevo.invoicing.invoice.domain.model.InvoicingSettings;
import com.keevo.invoicing.invoice.domain.model.LineInput;
import com.keevo.invoicing.invoice.domain.model.SellerSnapshot;
import com.keevo.invoicing.invoice.domain.model.TicketWidth;
import com.keevo.invoicing.invoice.domain.model.VatTreatment;
import com.keevo.invoicing.invoice.domain.port.out.InvoiceDocumentRenderer.RenderRequest;
import com.keevo.shared.capability.business.CompanyIdentity.Logo;
import com.keevo.shared.infrastructure.pdf.PdfDocumentFactory;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * P10 — the company logo as a pale watermark: one extra (soft-masked) image on every page of the A4 layouts (Keevo,
 * Classique, Moderne, Minimal) and of the credit note when the option is on and a logo exists; the texts are exactly
 * the same; nothing changes without the option, without logo, with an undecodable logo, nor on any ticket.
 *
 * <p>Visual check: {@code KEEVO_PDF_PREVIEWS=<dir>} writes every PDF there ({@code pdftoppm -png}).
 */
@DisplayName("Logo watermark on the A4 documents (P10)")
class LogoWatermarkRenderingTest {

    private static final Instant T0 = Instant.parse("2026-11-30T09:30:00Z");
    private static final Instant T1 = Instant.parse("2026-11-30T10:15:00Z");
    private static final InvoicingSettings SELLER = new InvoicingSettings("Tech Centre SARL",
            "Rue Joss, Akwa, Douala", "+237690000000", "M012345678901A", "RC/DLA/2020/B/1234", true,
            new BigDecimal("19.25"), true, "MTN MoMo 690000000", "Merci de votre confiance");
    private static final PdfDocumentFactory FACTORY = new PdfDocumentFactory();
    private static final InvoicePdfRenderer RENDERER = new InvoicePdfRenderer(FACTORY);
    private static final CreditNotePdfRenderer CREDIT_NOTES = new CreditNotePdfRenderer(FACTORY);

    /** {@code null} = the Keevo standard layout. */
    static Stream<Arguments> a4Layouts() {
        return Stream.of(Arguments.of((InvoiceTemplate) null), Arguments.of(InvoiceTemplate.CLASSIC),
                Arguments.of(InvoiceTemplate.MODERN), Arguments.of(InvoiceTemplate.MINIMAL));
    }

    static Stream<Arguments> tickets() {
        List<Arguments> out = new ArrayList<>();
        for (InvoiceTemplate t : InvoiceTemplate.values()) {
            if (t.narrow()) {
                for (TicketWidth w : TicketWidth.values()) out.add(Arguments.of(t, w));
            }
        }
        return out.stream();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("a4Layouts")
    @DisplayName("A4 invoice and quote: one faded image on every page, same texts; off / no logo → unchanged")
    void a4(InvoiceTemplate template) throws IOException {
        Logo logo = logo();
        for (Invoice invoice : List.of(longInvoice(), quote())) {
            String name = (template == null ? "keevo" : template.code()) + (invoice.isQuote() ? "-devis" : "-facture");
            byte[] off = RENDERER.render(request(invoice, logo, template, false));
            byte[] on = RENDERER.render(request(invoice, logo, template, true));
            byte[] noLogo = RENDERER.render(request(invoice, null, template, true));
            byte[] noLogoOff = RENDERER.render(request(invoice, null, template, false));
            preview(name + "-sans-filigrane", off);
            preview(name + "-filigrane", on);
            try (PDDocument a = Loader.loadPDF(off); PDDocument b = Loader.loadPDF(on)) {
                assertThat(b.getNumberOfPages()).isEqualTo(a.getNumberOfPages());
                if (!invoice.isQuote()) {
                    assertThat(b.getNumberOfPages()).as("the long invoice spans pages").isGreaterThan(1);
                }
                for (int i = 0; i < b.getNumberOfPages(); i++) {
                    assertThat(fadedImages(b.getPage(i))).as(name + " page " + (i + 1)).isEqualTo(1);
                    assertThat(fadedImages(a.getPage(i))).isZero();
                }
                assertThat(text(b)).isEqualTo(text(a));
            }
            assertThat(images(on)).isEqualTo(images(off) + pages(on));
            assertThat(images(noLogo)).isEqualTo(images(noLogoOff));
        }
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("tickets")
    @DisplayName("tickets and receipt (58, 80 mm, A4 sheet): never watermarked")
    void tickets(InvoiceTemplate template, TicketWidth width) throws IOException {
        Logo logo = logo();
        Invoice invoice = quote();
        RenderRequest off = new RenderRequest(invoice, SellerSnapshot.of(SELLER), logo, template, width, null, null,
                null, null, false);
        RenderRequest on = new RenderRequest(invoice, SellerSnapshot.of(SELLER), logo, template, width, null, null,
                null, null, true);
        byte[] pdf = RENDERER.render(on);
        assertThat(images(pdf)).isEqualTo(images(RENDERER.render(off)));
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            for (PDPage page : doc.getPages()) {
                assertThat(fadedImages(page)).isZero();
            }
        }
    }

    @Test
    @DisplayName("an undecodable logo: the PDF is produced, without watermark")
    void undecodableLogo() throws IOException {
        Logo broken = new Logo("pas une image".getBytes(), "image/png");
        Invoice invoice = quote();
        byte[] on = RENDERER.render(request(invoice, broken, InvoiceTemplate.CLASSIC, true));
        byte[] off = RENDERER.render(request(invoice, broken, InvoiceTemplate.CLASSIC, false));
        assertThat(images(on)).isEqualTo(images(off));
        try (PDDocument a = Loader.loadPDF(off); PDDocument b = Loader.loadPDF(on)) {
            assertThat(text(b)).isEqualTo(text(a));
        }
    }

    @Test
    @DisplayName("credit note: one faded image when on, same texts; off / no logo → unchanged")
    void creditNote() throws IOException {
        Logo logo = logo();
        Invoice invoice = Invoice.draft(UUID.randomUUID(), client(), lines(3), SELLER, null, T0)
                .issue("FAC-2026-000005", LocalDate.of(2026, 11, 30), SELLER, T1).markedPaid(T1, "Espèces", T1);
        List<CreditNoteLine> creditLines = CreditNote.creditLines(invoice, List.of(), null);
        CreditNote note = CreditNote.issue(UUID.randomUUID(), "AV-2026-000001", invoice, "Retour de marchandise",
                creditLines, null, T1, null);
        byte[] off = CREDIT_NOTES.render(note, invoice, logo, false);
        byte[] on = CREDIT_NOTES.render(note, invoice, logo, true);
        preview("avoir-sans-filigrane", off);
        preview("avoir-filigrane", on);
        try (PDDocument a = Loader.loadPDF(off); PDDocument b = Loader.loadPDF(on)) {
            assertThat(fadedImages(b.getPage(0))).isEqualTo(1);
            assertThat(fadedImages(a.getPage(0))).isZero();
            assertThat(text(b)).isEqualTo(text(a));
        }
        assertThat(images(CREDIT_NOTES.render(note, invoice, logo))).isEqualTo(images(off));
        assertThat(images(CREDIT_NOTES.render(note, invoice, null, true)))
                .isEqualTo(images(CREDIT_NOTES.render(note, invoice, null, false)));
    }

    @Test
    @DisplayName("Moderne: the watermark is visible on the grey page (its sheet background never covers it)")
    void modernVisible() throws IOException {
        // a square logo: 120 mm tall, it reaches above and below the white table card of the short quote
        BufferedImage square = new BufferedImage(400, 400, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = square.createGraphics();
        g.setColor(new Color(15, 118, 110));
        g.fillOval(0, 0, 400, 400);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(square, "png", out);
        Logo logo = new Logo(out.toByteArray(), "image/png");
        Invoice invoice = quote();
        BufferedImage off = page1(RENDERER.render(request(invoice, logo, InvoiceTemplate.MODERN, false)));
        BufferedImage on = page1(RENDERER.render(request(invoice, logo, InvoiceTemplate.MODERN, true)));
        // the centre band of the page (where the logo is drawn): the grey sheet shows it between the white cards
        int w = off.getWidth();
        int h = off.getHeight();
        int differing = 0;
        for (int y = (int) (h * 0.25); y < (int) (h * 0.75); y++) {
            for (int x = (int) (w * 0.25); x < (int) (w * 0.75); x++) {
                if (off.getRGB(x, y) != on.getRGB(x, y)) differing++;
            }
        }
        assertThat(differing).as("pixels changed by the watermark in the centre area").isGreaterThan(100);
    }

    private static BufferedImage page1(byte[] pdf) throws IOException {
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            return new org.apache.pdfbox.rendering.PDFRenderer(doc).renderImageWithDPI(0, 50, org.apache.pdfbox.rendering.ImageType.RGB);
        }
    }

    // ── samples ──────────────────────────────────────────────────────────────────────────────────────────

    private static RenderRequest request(Invoice invoice, Logo logo, InvoiceTemplate template, boolean watermark) {
        return new RenderRequest(invoice, SellerSnapshot.of(SELLER), logo, template, null, null, null, null, null,
                watermark);
    }

    private static ClientInfo client() {
        return new ClientInfo(UUID.randomUUID(), "Société Ndolo", "P098765432109Z", "Bonapriso, Douala",
                "+237677000111");
    }

    private static List<LineInput> lines(int n) {
        List<LineInput> lines = new ArrayList<>();
        for (int i = 1; i <= n; i++) {
            lines.add(new LineInput("Article numéro " + i, new BigDecimal("2"), 1_500L * i, VatTreatment.STANDARD));
        }
        return lines;
    }

    /** 70 lines: two pages or more on every A4 layout. */
    private static Invoice longInvoice() {
        return Invoice.draft(UUID.randomUUID(), client(), lines(70), SELLER, UUID.randomUUID(), T0)
                .issue("FAC-2026-000042", LocalDate.of(2026, 11, 30), SELLER, T1);
    }

    private static Invoice quote() {
        return Invoice.quote(UUID.randomUUID(), client(), lines(4), SELLER, UUID.randomUUID(), T0);
    }

    /** A wide coloured logo with a transparent background, like most company logos. */
    static Logo logo() throws IOException {
        BufferedImage img = new BufferedImage(600, 300, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(15, 118, 110));
        g.fillOval(10, 10, 280, 280);
        g.setColor(new Color(234, 88, 12));
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 120));
        g.drawString("TC", 320, 200);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return new Logo(out.toByteArray(), "image/png");
    }

    // ── helpers ──────────────────────────────────────────────────────────────────────────────────────────

    /** The watermark: the only image drawn at ≈ 8 % alpha (its soft mask holds no value above 10 %). */
    private static int fadedImages(PDPage page) throws IOException {
        int n = 0;
        for (var name : page.getResources().getXObjectNames()) {
            if (!page.getResources().isImageXObject(name)) continue;
            PDImageXObject image = (PDImageXObject) page.getResources().getXObject(name);
            PDImageXObject mask = image.getSoftMask();
            if (mask == null) continue;
            BufferedImage alpha = mask.getImage();
            int max = 0;
            for (int y = 0; y < alpha.getHeight(); y += 4) {
                for (int x = 0; x < alpha.getWidth(); x += 4) {
                    max = Math.max(max, alpha.getRaster().getSample(x, y, 0));
                }
            }
            if (max > 0 && max <= 26) n++;
        }
        return n;
    }

    private static int images(byte[] pdf) throws IOException {
        int n = 0;
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            for (var page : doc.getPages()) {
                for (var name : page.getResources().getXObjectNames()) {
                    if (page.getResources().isImageXObject(name)) n++;
                }
            }
        }
        return n;
    }

    private static int pages(byte[] pdf) throws IOException {
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            return doc.getNumberOfPages();
        }
    }

    private static String text(PDDocument doc) throws IOException {
        return new PDFTextStripper().getText(doc);
    }

    private static void preview(String name, byte[] pdf) throws IOException {
        String dir = System.getenv("KEEVO_PDF_PREVIEWS");
        if (dir != null && !dir.isBlank()) {
            Path out = Path.of(dir);
            Files.createDirectories(out);
            Files.write(out.resolve("P10-" + name + ".pdf"), pdf);
        }
    }
}
