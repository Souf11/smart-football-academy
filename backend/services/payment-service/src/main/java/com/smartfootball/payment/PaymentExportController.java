package com.smartfootball.payment;

import com.smartfootball.common.api.ExportWriter;
import org.springframework.data.domain.*;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController
class PaymentExportController {
    private final PaymentService payments;
    PaymentExportController(PaymentService payments) { this.payments = payments; }
    @GetMapping("/api/v1/payments/export") @PreAuthorize("hasRole('ADMIN') or @access.isFamilyOf(#playerId)")
    ResponseEntity<byte[]> export(@RequestParam(defaultValue = "xlsx") String format, @RequestParam(required = false) UUID playerId) {
        List<List<String>> rows = new ArrayList<>(); Page<PaymentDtos.PaymentView> page; int number = 0;
        do {
            page = payments.list(playerId, PageRequest.of(number++, 200, Sort.by("dueDate", "id")));
            for (var p : page) rows.add(List.of(p.id().toString(), p.playerId().toString(), p.planLabel(), p.amount().toPlainString(), p.dueDate().toString(), p.status()));
            if (rows.size() > 5000) throw new IllegalArgumentException("Narrow the export to at most 5,000 invoices.");
        } while (page.hasNext());
        byte[] output = ExportWriter.write(format, "Academy payments (MAD)", List.of("Invoice", "Player", "Plan", "Amount (MAD)", "Due date", "Status"), rows);
        return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=payments." + format)
                .contentType(MediaType.parseMediaType(format.equals("pdf") ? "application/pdf" : "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")).body(output);
    }
}
