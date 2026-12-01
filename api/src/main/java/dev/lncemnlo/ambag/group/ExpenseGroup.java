package dev.lncemnlo.ambag.group;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** A household, boarding house or trip whose members share expenses. */
@Entity
@Table(name = "expense_groups")
public class ExpenseGroup {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 60)
    private String name;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime createdAt;

    @OneToMany(mappedBy = "group", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<Member> members = new ArrayList<>();

    protected ExpenseGroup() {}

    public ExpenseGroup(String name) {
        this.name = name;
    }

    public Member addMember(String memberName) {
        Member member = new Member(this, memberName);
        members.add(member);
        return member;
    }

    /** FR-02: names are unique per group, ignoring case. */
    public Optional<Member> findMemberNamed(String memberName) {
        return members.stream().filter(m -> m.getName().equalsIgnoreCase(memberName)).findFirst();
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public List<Member> getMembers() {
        return members;
    }
}
