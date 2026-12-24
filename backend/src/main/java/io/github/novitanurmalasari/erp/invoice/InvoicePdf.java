package io.github.novitanurmalasari.erp.invoice;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import io.github.novitanurmalasari.erp.invoice.InvoiceDtos.InvoiceResponse;
import io.github.novitanurmalasari.erp.invoice.InvoiceDtos.LineResponse;
import org.openpdf.text.Document;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.FontFactory;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.ColumnText;
import org.openpdf.text.pdf.GrayColor;
import org.openpdf.text.pdf.PdfContentByte;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfPageEventHelper;
import org.openpdf.text.pdf.PdfWriter;
import org.springframework.stereotype.Component;

/**
 * Renders an invoice as an A4 PDF from the same data the API returns, so the document and
 * the screen can never disagree. Drafts and voided invoices carry a large mark across the
 * page, so they cannot be mistaken for a bill to pay.
 */
@Component
class InvoicePdf {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH);
    private static final Font TITLE = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18);
    private static final Font HEADING = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10);
    private static final Font BODY = FontFactory.getFont(FontFactory.HELVETICA, 10);
    private static final Font SMALL = FontFactory.getFont(FontFactory.HELVETICA, 8, Font.NORMAL, Color.GRAY);
    private static final Font TOTAL = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12);

    byte[] render(InvoiceResponse invoice, String companyName) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4, 48, 48, 56, 56);
        PdfWriter writer = PdfWriter.getInstance(document, out);
        String mark = switch (invoice.status()) {
            case DRAFT -> "DRAFT";
            case VOID -> "VOID";
            default -> null;
        };
        if (mark != null) {
            writer.setPageEvent(new Watermark(mark));
        }
        document.addTitle(title(invoice));
        document.addCreator("Mini ERP");
        document.open();

        document.add(new Paragraph(companyName, TITLE));
        Paragraph title = new Paragraph(title(invoice), HEADING);
        title.setSpacingAfter(16);
        document.add(title);

        PdfPTable facts = new PdfPTable(new float[] { 1, 2 });
        facts.setWidthPercentage(60);
        facts.setHorizontalAlignment(Element.ALIGN_LEFT);
        fact(facts, "Bill to", invoice.customer().name());
        fact(facts, "Issue date", invoice.issueDate() == null ? "Not issued" : date(invoice.issueDate()));
        fact(facts, "Due date", date(invoice.dueDate()));
        fact(facts, "Status", invoice.status().name() + (invoice.overdue() ? " (overdue)" : ""));
        facts.setSpacingAfter(18);
        document.add(facts);

        PdfPTable lines = new PdfPTable(new float[] { 0.5f, 4, 1, 2, 2 });
        lines.setWidthPercentage(100);
        lines.setHeaderRows(1);
        for (String header : new String[] { "#", "Description", "Qty", "Unit price", "Line total" }) {
            PdfPCell cell = cell(header, HEADING, header.equals("#") || header.equals("Description")
                    ? Element.ALIGN_LEFT : Element.ALIGN_RIGHT);
            cell.setBorder(Rectangle.BOTTOM);
            cell.setBackgroundColor(new GrayColor(0.93f));
            lines.addCell(cell);
        }
        for (LineResponse line : invoice.lines()) {
            lines.addCell(cell(Integer.toString(line.lineNo()), BODY, Element.ALIGN_LEFT));
            lines.addCell(cell(line.description(), BODY, Element.ALIGN_LEFT));
            lines.addCell(cell(Integer.toString(line.quantity()), BODY, Element.ALIGN_RIGHT));
            lines.addCell(cell(money(line.unitPrice()), BODY, Element.ALIGN_RIGHT));
            lines.addCell(cell(money(line.lineTotal()), BODY, Element.ALIGN_RIGHT));
        }
        lines.setSpacingAfter(12);
        document.add(lines);

        PdfPTable totals = new PdfPTable(new float[] { 2, 2 });
        totals.setWidthPercentage(45);
        totals.setHorizontalAlignment(Element.ALIGN_RIGHT);
        total(totals, "Subtotal", money(invoice.subtotal()), BODY);
        total(totals, "Tax " + invoice.taxRate().stripTrailingZeros().toPlainString() + " %",
                money(invoice.taxAmount()), BODY);
        total(totals, "Total", money(invoice.total()), TOTAL);
        document.add(totals);

        if (invoice.notes() != null) {
            Paragraph notes = new Paragraph("Notes: " + invoice.notes(), BODY);
            notes.setSpacingBefore(18);
            document.add(notes);
        }
        Paragraph footer = new Paragraph("Generated by Mini ERP. Amounts in Indonesian rupiah (IDR).", SMALL);
        footer.setSpacingBefore(28);
        document.add(footer);
        document.close();
        return out.toByteArray();
    }

    static String title(InvoiceResponse invoice) {
        return invoice.number() == null ? "Draft invoice" : "Invoice " + invoice.number();
    }

    /** Indonesian notation: Rp 1.440.780,00 */
    static String money(BigDecimal amount) {
        DecimalFormat format = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.of("id", "ID")));
        return "Rp " + format.format(amount);
    }

    private static String date(LocalDate date) {
        return DATE.format(date);
    }

    private static void fact(PdfPTable table, String label, String value) {
        table.addCell(cell(label, HEADING, Element.ALIGN_LEFT));
        table.addCell(cell(value, BODY, Element.ALIGN_LEFT));
    }

    private static void total(PdfPTable table, String label, String value, Font font) {
        table.addCell(cell(label, font, Element.ALIGN_LEFT));
        table.addCell(cell(value, font, Element.ALIGN_RIGHT));
    }

    private static PdfPCell cell(String text, Font font, int alignment) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBorder(Rectangle.NO_BORDER);
        cell.setHorizontalAlignment(alignment);
        cell.setPaddingTop(4);
        cell.setPaddingBottom(5);
        return cell;
    }

    /** A large, light, diagonal word behind the content of every page. */
    private static final class Watermark extends PdfPageEventHelper {

        private final String text;

        Watermark(String text) {
            this.text = text;
        }

        @Override
        public void onEndPage(PdfWriter writer, Document document) {
            PdfContentByte under = writer.getDirectContentUnder();
            Font font = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 110, Font.NORMAL, new GrayColor(0.88f));
            Rectangle page = document.getPageSize();
            ColumnText.showTextAligned(under, Element.ALIGN_CENTER, new Phrase(text, font),
                    page.getWidth() / 2, page.getHeight() / 2, 45);
        }
    }
}
