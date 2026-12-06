package dev.luigrocha.finance.payment;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Writes the payment register CSV to {@code <app.export.dir>/registro_pagos.csv} so other tools can sync it.
 * Disabled when the property is empty (default). Best effort: failures are logged and never propagated.
 */
@Component
public class PaymentRegisterExporter {

    static final String FILE_NAME = "registro_pagos.csv";
    private static final Logger log = LoggerFactory.getLogger(PaymentRegisterExporter.class);

    private final Path dir;

    public PaymentRegisterExporter(@Value("${app.export.dir:}") String dir) {
        this.dir = dir == null || dir.isBlank() ? null : Path.of(dir.trim());
    }

    public boolean enabled() {
        return dir != null;
    }

    /** Atomically replaces the export file: write to a temp file in the same directory, then move it. */
    public void write(String csv) {
        if (dir == null) {
            return;
        }
        Path tmp = null;
        try {
            Files.createDirectories(dir);
            tmp = Files.createTempFile(dir, ".registro_pagos", ".tmp");
            Files.writeString(tmp, csv, StandardCharsets.UTF_8);
            Path target = dir.resolve(FILE_NAME);
            try {
                Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException | RuntimeException ex) {
            log.warn("Could not write payment register export to {}: {}", dir, ex.toString());
            deleteQuietly(tmp);
        }
    }

    private static void deleteQuietly(Path tmp) {
        if (tmp == null) {
            return;
        }
        try {
            Files.deleteIfExists(tmp);
        } catch (IOException ex) {
            log.debug("Could not delete temp export file {}", tmp, ex);
        }
    }
}
