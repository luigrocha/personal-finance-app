package dev.luigrocha.finance.space;

import static dev.luigrocha.finance.space.AccessLevel.EDIT;
import static dev.luigrocha.finance.space.AccessLevel.VIEW;
import static dev.luigrocha.finance.space.Section.MEMBERS;

import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Members of a space and the caller's own permissions (ADR 0011). Inviting members is phase 4. */
@RestController
@RequestMapping("/api/v1/spaces/{spaceId}")
@Tag(name = "Members")
public class MemberController {

    private final MemberService service;

    public MemberController(MemberService service) {
        this.service = service;
    }

    @GetMapping("/me")
    @RequiresMembership("every member reads their own permissions")
    public MyPermissionsDto me() {
        return service.me();
    }

    @GetMapping("/members")
    @RequiresPermission(section = MEMBERS, level = VIEW)
    public List<MemberDto> list() {
        return service.list();
    }

    @PatchMapping("/members/{memberId}")
    @RequiresPermission(section = MEMBERS, level = EDIT)
    public MemberDto update(@PathVariable Long memberId, @RequestBody UpdateMemberRequest request) {
        return service.update(memberId, request);
    }

    @DeleteMapping("/members/{memberId}")
    @RequiresMembership("anyone may leave; removing someone else needs MEMBERS EDIT (checked by the service)")
    public ResponseEntity<Void> remove(@PathVariable Long memberId) {
        service.remove(memberId);
        return ResponseEntity.noContent().build();
    }
}
