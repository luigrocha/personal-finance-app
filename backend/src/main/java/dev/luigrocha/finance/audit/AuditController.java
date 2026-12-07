package dev.luigrocha.finance.audit;

import static dev.luigrocha.finance.space.AccessLevel.VIEW;
import static dev.luigrocha.finance.space.Section.MEMBERS;

import dev.luigrocha.finance.space.RequiresPermission;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** "Historial" of a space: who changed members, invitations and data (ADR 0013). */
@RestController
@RequestMapping("/api/v1/spaces/{spaceId}/audit")
@Tag(name = "Audit")
public class AuditController {

    private final AuditService service;

    public AuditController(AuditService service) {
        this.service = service;
    }

    /** Newest first; {@code before} is the id of the last entry already shown ("Ver más"). */
    @GetMapping
    @RequiresPermission(section = MEMBERS, level = VIEW)
    public List<AuditEventDto> list(@RequestParam(required = false) Integer limit,
                                    @RequestParam(required = false) Long before) {
        return service.list(limit, before);
    }
}
