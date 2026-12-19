package dev.lncemnlo.ambag.group;

import dev.lncemnlo.ambag.web.ApiException;
import dev.lncemnlo.ambag.group.GroupDtos.GroupResponse;
import dev.lncemnlo.ambag.group.GroupDtos.MemberResponse;
import jakarta.persistence.EntityManager;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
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
            throw nameTaken(group, existing);
        });
        Member member = group.addMember(cleaned);
        groups.flush();
        return MemberResponse.from(member);
    }

    @Transactional
    public MemberResponse renameMember(long groupId, long memberId, String name) {
        ExpenseGroup group = find(groupId);
        Member member = findMember(group, memberId);
        String cleaned = name.strip();
        // Their own name doesn't count, so "ana" can become "Ana".
        group.findMemberNamed(cleaned).filter(existing -> existing != member).ifPresent(existing -> {
            throw nameTaken(group, existing);
        });
        member.rename(cleaned);
        groups.flush();
        return MemberResponse.from(member);
    }

    /** FR-06: someone with expenses or payments stays, or everyone else's balances would change. */
    @Transactional
    public void removeMember(long groupId, long memberId) {
        ExpenseGroup group = find(groupId);
        Member member = findMember(group, memberId);
        group.getMembers().remove(member);
        try {
            groups.flush();
        } catch (DataIntegrityViolationException e) {
            // The foreign keys decide, so an expense added at the same moment counts too.
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Person has expenses or payments",
                    member.getName() + " is in this group's expenses or payments. Change or delete those first.");
        }
    }

    private static Member findMember(ExpenseGroup group, long memberId) {
        return group.getMembers().stream()
                .filter(m -> m.getId() == memberId)
                .findFirst()
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND, "Person not found", "They may have been removed already."));
    }

    private static ApiException nameTaken(ExpenseGroup group, Member existing) {
        return new ApiException(
                HttpStatus.CONFLICT,
                "Name already in this group",
                existing.getName() + " is already in " + group.getName()
                        + ". Use a nickname or last initial to tell them apart.");
    }

    private ExpenseGroup find(long id) {
        return groups.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Group not found", "It may have been removed."));
    }
}
