package dev.lncemnlo.ambag.group;

import dev.lncemnlo.ambag.group.GroupDtos.AddMemberRequest;
import dev.lncemnlo.ambag.group.GroupDtos.CreateGroupRequest;
import dev.lncemnlo.ambag.group.GroupDtos.GroupResponse;
import dev.lncemnlo.ambag.group.GroupDtos.MemberResponse;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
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
    public ResponseEntity<MemberResponse> addMember(@PathVariable long id, @Valid @RequestBody AddMemberRequest request) {
        MemberResponse member = service.addMember(id, request.name());
        return ResponseEntity.created(URI.create("/api/groups/" + id)).body(member);
    }
}
