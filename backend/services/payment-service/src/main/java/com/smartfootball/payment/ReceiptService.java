package com.smartfootball.payment;

import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.springframework.stereotype.Service;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.text.Normalizer;
import java.util.List;

@Service
class ReceiptService {
    byte[] render(Payment payment) {
        try (PDDocument pdf = new PDDocument(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            PDPage page = new PDPage(); pdf.addPage(page);
            try (PDPageContentStream content = new PDPageContentStream(pdf, page)) {
                content.beginText(); content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                content.newLineAtOffset(50, 740); content.setLeading(24);
                for (String line : List.of("SMART FOOTBALL ACADEMY - RECU DE PAIEMENT",
                        "Academie : " + payment.getAcademyId(),
                        "Recu : SFA-" + payment.getId().toString().toUpperCase(java.util.Locale.ROOT),
                        "Joueur : " + payment.getPlayerId(), "Cotisation : " + payment.getPlanLabel(),
                        "Montant : " + payment.getAmount().toPlainString() + " MAD", "Echeance : " + payment.getDueDate(),
                        "Encaisse le : " + payment.getPaidAt(), "Mode : " + payment.getMode(),
                        "Reference : " + payment.getSettlementReference(), "Enregistre par : " + payment.getReceivedBy())) {
                    content.showText(ascii(line)); content.newLine();
                }
                content.endText();
            }
            pdf.save(output); return output.toByteArray();
        } catch (IOException ex) { throw new IllegalStateException("Receipt generation failed", ex); }
    }
    private String ascii(String text) {
        // Built-in PDF fonts do not carry Arabic glyphs; identifiers/amounts remain lossless.
        return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "").replaceAll("[^\\x20-\\x7E]", "?");
    }
}
