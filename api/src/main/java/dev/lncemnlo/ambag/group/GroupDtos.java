package dev.lncemnlo.ambag.group;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.List;

public final class GroupDtos {

    private GroupDtos() {}

    public record CreateGroupRequest(
            @NotBlank(message = "Enter a group name, like Unit 4B or Siargao 2026.")
                    @Size(max = 60, message = "Keep the group name to 60 characters.")
                    String name) {}

    public record AddMemberRequest(
            @NotBlank(message = "Enter the person's name.")
                    @Size(max = 40, message = "Keep the name to 40 characters.")
                    String name) {}

    public record MemberResponse(long id, String name) {
        static MemberResponse from(Member member) {
            return new MemberResponse(member.getId(), member.getName());
        }
    }

    public record GroupResponse(long id, String name, OffsetDateTime createdAt, List<MemberResponse> members) {
        static GroupResponse from(ExpenseGroup group) {
            return new GroupResponse(
                    group.getId(),
                    group.getName(),
                    group.getCreatedAt(),
                    group.getMembers().stream().map(MemberResponse::from).toList());
        }
    }
}
