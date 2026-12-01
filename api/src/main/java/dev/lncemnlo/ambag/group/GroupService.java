package dev.lncemnlo.ambag.group;

import dev.lncemnlo.ambag.web.ApiException;
import dev.lncemnlo.ambag.group.GroupDtos.GroupResponse;
import dev.lncemnlo.ambag.group.GroupDtos.MemberResponse;
import jakarta.persistence.EntityManager;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GroupService {

    private final ExpenseGroupRepository groups;
    private final EntityManager entityManager;

    public GroupService(ExpenseGroupRepository groups, EntityManager entityManager) {
        this.groups = groups;
        this.entityManager = entityManager;
    }

    @Transactional(readOnly = true)
    public List<GroupResponse> list() {
        return groups.findAllByOrderByCreatedAtDescIdDesc().stream().map(GroupResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public GroupResponse get(long id) {
        return GroupResponse.from(find(id));
    }

    @Transactional
    public GroupResponse create(String name) {
        ExpenseGroup group = groups.saveAndFlush(new ExpenseGroup(name.strip()));
        entityManager.refresh(group); // load created_at set by the database
        return GroupResponse.from(group);
    }

    @Transactional
    public MemberResponse addMember(long groupId, String name) {
        ExpenseGroup group = find(groupId);
        String cleaned = name.strip();
        group.findMemberNamed(cleaned).ifPresent(existing -> {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Name already in this group",
                    existing.getName() + " is already in " + group.getName()
                            + ". Use a nickname or last initial to tell them apart.");
        });
        Member member = group.addMember(cleaned);
        groups.flush();
        return MemberResponse.from(member);
    }

    private ExpenseGroup find(long id) {
        return groups.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Group not found", "It may have been removed."));
    }
}
