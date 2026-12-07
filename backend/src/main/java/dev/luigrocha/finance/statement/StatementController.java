package dev.luigrocha.finance.statement;

import static dev.luigrocha.finance.space.AccessLevel.EDIT;
import static dev.luigrocha.finance.space.AccessLevel.VIEW;
import static dev.luigrocha.finance.space.Section.IMPORT;
import static dev.luigrocha.finance.space.Section.TRANSACTIONS;

import dev.luigrocha.finance.account.Institution;
import dev.luigrocha.finance.common.error.BadRequestException;
import dev.luigrocha.finance.space.RequiresPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.net.URI;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/spaces/{spaceId}/statements")
@Tag(name = "Statements")
public class StatementController {

    private final StatementImportService importService;
    private final StatementService statementService;

    public StatementController(StatementImportService importService, StatementService statementService) {
        this.importService = importService;
        this.statementService = statementService;
    }

    @Operation(summary = "Import a credit-card statement PDF",
            description = "Parses the PDF with the bank-specific parser, categorizes transactions and checks "
                    + "reconciliation. Unknown layouts return 422 'Unsupported statement layout'.")
    @PostMapping(path = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @RequiresPermission(section = IMPORT, level = EDIT)
    public ResponseEntity<StatementSummary> importStatement(@PathVariable Long spaceId,
                                                            @RequestPart("file") MultipartFile file,
                                                            @RequestParam Institution institution,
                                                            @RequestParam Long accountId) {
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new BadRequestException("Could not read uploaded file");
        }
        StatementSummary summary = importService.importPdf(bytes, institution, accountId);
        return ResponseEntity.created(URI.create("/api/v1/spaces/" + spaceId + "/statements/" + summary.id()))
                .body(summary);
    }

    @GetMapping
    @RequiresPermission(section = {IMPORT, TRANSACTIONS}, level = VIEW)
    public List<StatementSummary> list(@RequestParam(required = false) Long accountId) {
        return statementService.list(accountId);
    }
}
