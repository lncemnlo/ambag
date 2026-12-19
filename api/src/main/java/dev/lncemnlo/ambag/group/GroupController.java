package dev.lncemnlo.ambag.group;

import dev.lncemnlo.ambag.group.GroupDtos.CreateGroupRequest;
import dev.lncemnlo.ambag.group.GroupDtos.GroupResponse;
import dev.lncemnlo.ambag.group.GroupDtos.MemberRequest;
import dev.lncemnlo.ambag.group.GroupDtos.MemberResponse;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/groups")
public class GroupController {

    private final GroupService service;

    public GroupController(GroupService service) {
        this.service = service;
    }

    @GetMapping
    public List<GroupResponse> list() {
        return service.list();
    }

    @GetMapping("/{id}")
    public GroupResponse get(@PathVariable long id) {
        return service.get(id);
    }

    @PostMapping
    public ResponseEntity<GroupResponse> create(@Valid @RequestBody CreateGroupRequest request) {
        GroupResponse group = service.create(request.name());
        return ResponseEntity.created(URI.create("/api/groups/" + group.id())).body(group);
    }

    @PostMapping("/{id}/members")
    public ResponseEntity<MemberResponse> addMember(@PathVariable long id, @Valid @RequestBody MemberRequest request) {
        MemberResponse member = service.addMember(id, request.name());
        return ResponseEntity.created(URI.create("/api/groups/" + id)).body(member);
    }

    @PutMapping("/{id}/members/{memberId}")
    public MemberResponse renameMember(
            @PathVariable long id, @PathVariable long memberId, @Valid @RequestBody MemberRequest request) {
        return service.renameMember(id, memberId, request.name());
    }

    @DeleteMapping("/{id}/members/{memberId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeMember(@PathVariable long id, @PathVariable long memberId) {
        service.removeMember(id, memberId);
    }
}
