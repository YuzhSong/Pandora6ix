package com.pandora6ix.backend.api;

import com.pandora6ix.backend.domain.task.TaskKind;
import com.pandora6ix.backend.domain.task.TimeKind;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.time.LocalDate;
import java.util.List;

/** Command fields are intentionally explicit: tenant and actor never come from JSON. */
public final class Contracts {
    private Contracts() {}

    public record CrmInternalEventCreate(@NotBlank @Size(max = 160) String title,
                             @NotNull LocalDate eventDate,
                             @NotBlank @Size(max = 160) String location,
                             @Size(max = 2000) String note,
                             @NotEmpty @Size(max = 100) List<@NotBlank @Size(max = 36) String> customerIds) {}

    public record CrmMemberAwardCreate(@NotBlank @Size(max = 36) String customerId,
                             @NotBlank String month,
                             @NotBlank String kind,
                             @NotBlank @Size(max = 160) String title,
                             @NotNull @DecimalMin("0") @Digits(integer = 10, fraction = 2) java.math.BigDecimal valueAmount,
                             @Size(max = 2000) String note) {}


    /** The owner is always taken from the bearer session, never from this command. */
    public record PersonalDailyItemInput(
            @NotBlank @Size(max = 36) String id, @NotNull LocalDate date,
            @NotBlank @Size(max = 20000) String content, @NotNull Boolean done, LocalDate endDate,
            Integer startMinute, Integer endMinute) {}

    public record CrmMallOrderBatch(@NotEmpty @Size(max = 1000) List<@NotNull @Valid CrmMallOrderRow> rows) {}
    public record CrmMallOrderRow(@Min(2) int rowNumber, @NotNull @Size(max = 20) java.util.Map<String,String> values, @Size(max = 32) String savings) {}
    public record CrmMallPeriodCreate(@NotNull LocalDate startsOn) {}

    public record CustomerImport(@NotNull @Size(min = 1, max = 100) List<CustomerImportRow> rows) {}

    public record CustomerImportRow(
            @NotNull @Min(2) Integer rowNumber,
            @NotBlank @Size(max = 128) String name,
            @NotBlank @Pattern(regexp = "PERSONAL|ENTERPRISE") String customerType,
            @NotBlank @Pattern(regexp = "MALL|TICKETING|OFFLINE|OTHER") String source,
            @NotBlank @Pattern(regexp = "[A-Za-z0-9._-]{1,128}") String sourceCustomerId, CrmProfileDetails details,
            @Size(min = 1, max = 36) String ownerUserId) {}

    public record CrmCustomerCreate(
            @NotBlank @Size(max = 128) String name,
            @NotBlank @Pattern(regexp = "PERSONAL|ENTERPRISE") String customerType,
            @NotBlank @Pattern(regexp = "MALL|TICKETING|OFFLINE|OTHER") String source,
            @NotBlank @Pattern(regexp = "[A-Za-z0-9._-]{1,128}") String sourceCustomerId, CrmProfileDetails details,
            @Size(min = 1, max = 36) String departmentId, @Size(min = 1, max = 36) String ownerUserId) {}

    public record CrmCustomerDepartment(@NotNull @Min(0) Long expectedVersion, @Size(min = 1, max = 36) String departmentId) {}

    public record CrmCustomerOwner(@NotNull @Min(0) Long expectedVersion, @Size(min = 1, max = 36) String ownerUserId,
            @Size(max = 40) List<String> visibleFields, @Size(max = 2000) String serviceInstruction,
            java.time.OffsetDateTime ownerExpiresAt) {
        public CrmCustomerOwner(Long version, String owner) { this(version, owner, List.of(), null, null); }
        public CrmCustomerOwner(Long version, String owner, List<String> fields, String instruction) {
            this(version,owner,fields,instruction,null);
        }
    }

    public record CrmContactEntry(@NotBlank @Size(min = 1, max = 36) String userId,
            @Size(max = 40) List<String> visibleFields, @NotBlank @Size(max = 2000) String serviceInstruction,
            @NotNull java.time.OffsetDateTime ownerExpiresAt) {}

    public record CrmCustomerContactsCommand(@NotNull @Min(0) Long expectedVersion,
            @NotNull @Size(max = 50) List<@Valid CrmContactEntry> contacts) {}

    public record EmploymentContract(@Size(max = 36) String employeeUserId,
            @NotBlank @Size(max = 128) String title, @NotNull LocalDate startDate, @NotNull LocalDate endDate,
            @Size(max = 2000) String notes, @Min(0) Long version,
            @Size(max = 128) String signerName, @Size(max = 128) String jobTitle,
            @Size(max = 2000) String duties, @Size(max = 256) String workLocation,
            @Size(max = 1000) String compensation,
            @DecimalMin("0") @Digits(integer = 10, fraction = 2) java.math.BigDecimal monthlySalary,
            Boolean clearMonthlySalary) {}

    public record CrmCustomerEdit(
            @NotNull @Min(0) Long expectedVersion,
            @NotBlank @Size(max = 128) String name,
            @NotBlank @Pattern(regexp = "PERSONAL|ENTERPRISE") String customerType, CrmProfileDetails details) {}

    public record CrmProfileDetails(
            @Size(max = 128) String contactName, @Size(max = 33) String phone, @Size(max = 254) String email,
            @Size(max = 128) String membershipNumber, @Size(max = 128) String membershipTier,
            @Pattern(regexp = "ACTIVE|EXPIRED|SUSPENDED") String membershipStatus, @Size(max = 10) String membershipExpiresOn,
            @Size(max = 100) List<java.util.Map<String,String>> mallRecords, Boolean isMember,
            @Size(max = 256) String sourceDetail) {
        public CrmProfileDetails(String contactName, String phone, String email, String membershipNumber, String membershipTier,
                String membershipStatus, String membershipExpiresOn, List<java.util.Map<String,String>> mallRecords) {
            this(contactName, phone, email, membershipNumber, membershipTier, membershipStatus, membershipExpiresOn, mallRecords, null, null);
        }
        public CrmProfileDetails(String contactName, String phone, String email, String membershipNumber, String membershipTier,
                String membershipStatus, String membershipExpiresOn, List<java.util.Map<String,String>> mallRecords, Boolean isMember) {
            this(contactName, phone, email, membershipNumber, membershipTier, membershipStatus, membershipExpiresOn, mallRecords, isMember, null);
        }
        public CrmProfileDetails(String contactName, String phone, String email, String membershipNumber, String membershipTier,
                String membershipStatus, String membershipExpiresOn) {
            this(contactName, phone, email, membershipNumber, membershipTier, membershipStatus, membershipExpiresOn, null);
        }
    }

    public record CrmActivityCreate(
            @NotBlank @Size(max = 64) String activityType,
            @NotBlank @Size(max = 128) String title,
            @NotNull LocalDate occurredOn,
            @Size(max = 2000) String note, @Size(max = 36) String executorUserId) {
        public CrmActivityCreate(String type, String title, LocalDate date, String note) { this(type,title,date,note,null); }
    }

    public record CrmFollowupCreate(
            @NotBlank @Pattern(regexp = "[a-fA-F0-9-]{36}") String requestId,
            @NotNull java.time.OffsetDateTime occurredAt,
            @NotBlank @Size(max = 64) String method,
            @NotBlank @Size(max = 2000) String content,
            @Size(max = 2000) String feedback, @Size(max = 2000) String outcome,
            java.time.OffsetDateTime nextContactAt,
            @Size(max = 36) String activityId, @Size(max = 36) String executorUserId, @Size(max = 36) String contactPlanId) {}

    public record CrmServiceUseCreate(
            @NotBlank @Pattern(regexp = "[a-fA-F0-9-]{36}") String requestId,
            @NotNull java.time.OffsetDateTime occurredAt,
            @NotBlank @Pattern(regexp = "COMPLETED|CANCELLED") String result,
            @Size(max = 2000) String note, @Size(max = 36) String executorUserId) {}

    public record CrmEntitlementCreate(
            @NotBlank @Pattern(regexp = "BENEFIT|SERVICE") String kind,
            @NotBlank @Size(max = 128) String title,
            @Size(max = 2000) String note) {}

    public record CrmEntitlementStatus(
            @NotNull @Min(0) Long expectedVersion,
            @NotBlank @Pattern(regexp = "PENDING|COMPLETED") String status) {}

    public record CrmContactPlanCreate(@Pattern(regexp="[a-fA-F0-9-]{36}") String requestId, @NotNull java.time.OffsetDateTime dueAt,
            @NotBlank @Size(max=2000) String instruction, @NotBlank @Size(max=36) String executorUserId) {}
    public record CrmContactPlanEdit(@NotNull @Min(0) Long expectedVersion,
            @NotNull java.time.OffsetDateTime dueAt, @NotBlank @Size(max=2000) String instruction,
            @NotBlank @Size(max=36) String executorUserId) {}
    public record CrmContactPlanCancel(@NotNull @Min(0) Long expectedVersion) {}
    public record CrmEntitlementEnabled(@NotNull @Min(0) Long expectedVersion, @NotNull Boolean enabled) {}

    public record Login(
            @Size(max = 257) String accountIdentifier,
            @Size(max = 128) String enterpriseDomain,
            @Size(max = 128) String loginName,
            @NotBlank @Size(max = 72) String password) {}

    public record PushDeviceRegistration(
            @NotBlank @Size(max = 36) String installationId,
            @NotBlank @Size(max = 256) String registrationId) {}

    public record Password(
            @NotBlank String currentPassword,
            @NotBlank @Size(min = 10, max = 72) String newPassword) {}

    public record EnterpriseCreate(
            @NotBlank @Size(max = 128) @Pattern(regexp = "[a-z0-9][a-z0-9-]{0,127}")
                    String loginDomain,
            @NotBlank @Size(max = 128) String name,
            @Size(max = 64) String businessTimezone,
            @NotBlank @Size(max = 128) String adminLoginName,
            @NotBlank @Size(min = 10, max = 72) String adminPassword,
            @NotBlank @Size(max = 128) String adminDisplayName) {}

    public record EnterprisePatch(
            @NotNull @Min(0) Long expectedVersion,
            @Size(min = 1, max = 128) String name,
            @Size(max = 64) String businessTimezone) {}

    public record OrgCreate(
            @NotBlank @Size(max = 128) String name, @NotBlank String kind, String parentId) {}

    public record OrgPatch(
            @NotNull @Min(0) Long expectedVersion,
            @NotBlank @Size(max = 128) String name,
            @NotBlank String kind,
            String parentId) {}

    public record OrgDelete(@NotNull @Min(0) Long expectedVersion) {}

    public record UserPasswordReset(
            @NotNull @Min(0) Long expectedVersion,
            @NotBlank @Size(min = 10, max = 72) String newPassword) {}

    public record UserDeparture(@NotNull @Min(0) Long expectedVersion, @NotNull LocalDate departureDate) {}
    public record UserDepartureReversal(@NotNull @Min(0) Long expectedVersion, String orgUnitId) {}

    public record ManagerReplacement(@NotNull @Min(0) Long expectedVersion,
            @NotBlank String successorUserId, @NotNull @Min(0) Long successorExpectedVersion,
            @NotBlank @Size(max=128) String successorJobTitle, @NotBlank @Size(max=128) String formerJobTitle, String formerOrgUnitId) {}

    public record UserJobChange(
            @NotNull @Min(0) Long expectedVersion,
            @Size(max = 128) String jobTitle, String orgUnitId, String supervisorUserId,
            @NotEmpty List<@NotBlank String> roles) {}

    public record UserCreate(
            @NotBlank @Size(max = 128) String loginName,
            @NotBlank @Size(min = 10, max = 72) String password,
            @NotBlank @Size(max = 128) String displayName,
            String orgUnitId,
            String supervisorUserId,
            @Size(max = 128) String jobTitle,
            @NotEmpty List<@NotBlank String> roles,
            @NotBlank @Pattern(regexp = "MALE|FEMALE") String gender,
            @NotBlank @Pattern(regexp = "[0-9]{15}|[0-9]{17}[0-9X]") String idNumber,
            @NotBlank @Size(min = 6, max = 24) @Pattern(regexp = "[+]?[0-9 ()-]+") String phoneNumber) {}

    public record UserPatch(
            @NotNull @Min(0) Long expectedVersion,
            @NotBlank @Size(max = 128) String displayName,
            String orgUnitId,
            String supervisorUserId,
            @Size(max = 128) String jobTitle,
            @NotBlank String status,
            @NotEmpty List<@NotBlank String> roles,
            @Pattern(regexp = "MALE|FEMALE") String gender,
            @Pattern(regexp = "[0-9]{15}|[0-9]{17}[0-9X]") String idNumber,
            @Size(min = 6, max = 24) @Pattern(regexp = "[+]?[0-9 ()-]+") String phoneNumber,
            @Size(min = 1, max = 128) String loginName) {}

    /**
     * 用户头像：客户端压缩后的图片 data URL（如 data:image/jpeg;base64,...），
     * 上限 768_000 字符（约 560KB 图片），服务端只校验类型与体积
     */
    public record UserAvatar(@NotBlank @Size(max = 768_000) String dataUrl) {}

    public record TagCreate(
            @NotBlank @Size(max = 64) String name,
            @NotBlank @Pattern(regexp = "#[0-9A-Fa-f]{6}") String colorHex) {}

    public record TagPatch(
            @NotNull @Min(0) Long expectedVersion,
            @Size(min = 1, max = 64) String name,
            @Pattern(regexp = "#[0-9A-Fa-f]{6}") String colorHex) {}

    public record Recurrence(@NotNull @Pattern(regexp = "DAILY|WEEKLY|MONTHLY") String frequency,
            @NotNull @Min(1) @Max(365) Integer interval, @Size(max = 7) List<Integer> weekdays) {}

    public record CustomerTaskAssignment(@NotBlank String customerId, @NotNull @Min(0) Long expectedCustomerVersion,
            @NotBlank String ownerUserId, @Size(max=40) List<@NotBlank String> visibleFields,
            @Size(max=2000) String serviceInstruction) {}

    public record TaskCreate(
            @NotNull TaskKind kind,
            @NotBlank @Size(max = 255) String title,
            @Size(max = 20000) String description,
            @NotNull @Min(1) @Max(5) Integer priorityLevel,
            @NotNull TimeKind timeKind,
            @NotNull LocalDate startDate,
            @NotNull LocalDate endDate,
            String startTime,
            String endTime,
            @Size(max = 100) List<@NotBlank String> recipientIds,
            @Size(max = 100) List<@NotBlank String> tagIds,
            String primaryTagId,
            @Valid Recurrence recurrence, Boolean companyWide, @Valid CustomerTaskAssignment customerAssignment) {
        public TaskCreate(TaskKind kind, String title, String description, Integer priorityLevel,
                TimeKind timeKind, LocalDate startDate, LocalDate endDate, String startTime,
                String endTime, List<String> recipientIds, List<String> tagIds, String primaryTagId,
                Recurrence recurrence, Boolean companyWide) {
            this(kind,title,description,priorityLevel,timeKind,startDate,endDate,startTime,endTime,recipientIds,tagIds,primaryTagId,recurrence,companyWide,null);
        }
        public TaskCreate(TaskKind kind, String title, String description, Integer priorityLevel,
                TimeKind timeKind, LocalDate startDate, LocalDate endDate, String startTime,
                String endTime, List<String> recipientIds, List<String> tagIds, String primaryTagId) {
            this(kind, title, description, priorityLevel, timeKind, startDate, endDate,
                    startTime, endTime, recipientIds, tagIds, primaryTagId, null, false);
        }
    }

    public record TaskPatch(
            @NotNull @Min(0) Long expectedVersion,
            @NotBlank @Size(max = 255) String title,
            @Size(max = 20000) String description,
            @NotNull @Min(1) @Max(5) Integer priorityLevel,
            @NotNull TimeKind timeKind,
            @NotNull LocalDate startDate,
            @NotNull LocalDate endDate,
            String startTime,
            String endTime,
            @Size(max = 100) List<@NotBlank String> tagIds,
            String primaryTagId,
            @Size(min = 1, max = 100) List<@NotBlank String> recipientIds,
            TaskKind kind, Boolean companyWide) {}

    public record Progress(
            @NotNull @Min(0) Long expectedVersion,
            @Min(0) @Max(100) Integer progressPercent,
            @Size(max = 20000) String note) {}

    public record ScopeVersion(@NotBlank String taskId, @NotNull @Min(0) Long taskVersion,
            String assignmentId, @Min(0) Long assignmentVersion) {}
    public record ScopedEdit(@NotBlank @Pattern(regexp="SINGLE|THIS_AND_FUTURE") String scope,
            @NotNull @Valid TaskPatch task,
            @NotNull @Size(min=1,max=366) List<@Valid ScopeVersion> versions) {}
    public record ScopedStatus(@NotBlank @Pattern(regexp="SINGLE|THIS_AND_FUTURE") String scope,
            @NotBlank @Pattern(regexp="NOT_STARTED|IN_PROGRESS|COMPLETED") String workStatus,
            @Size(max=20000) String note,
            @NotNull @Size(min=1,max=366) List<@Valid ScopeVersion> versions) {}

    public record AssignmentStatus(
            @NotNull @Min(0) Long expectedVersion,
            @NotBlank @Pattern(regexp="NOT_STARTED|IN_PROGRESS|COMPLETED") String workStatus,
            @Size(max=20000) String note) {}

    public record Complete(@NotNull @Min(0) Long expectedAssignmentVersion) {}

    public record ReviewDecision(
            @NotNull @Min(0) Long expectedVersion,
            @NotBlank @Pattern(regexp = "APPROVE|REJECT") String decision,
            @Size(max = 20000) String comment) {}

    public record CompletionRequest(
            @NotNull @Min(0) Long expectedVersion, @Size(max = 20000) String note) {}

    public record Decision(
            @NotNull @Min(0) Long expectedVersion,
            @NotBlank @Pattern(regexp = "ACCEPT|REJECT") String decision,
            @Size(max = 20000) String comment) {}

    public record EntryCreate(
            @NotBlank @Size(max = 128) String clientEntryKey,
            @NotBlank @Size(max = 20000) String content) {}

    public record JournalCreate(
            @NotNull LocalDate workDate,
            @NotEmpty @Size(max = 100) List<@NotNull @Valid EntryCreate> entries,
            @Size(max = 100) List<@NotBlank String> tagIds,
            String primaryTagId) {}

    public record EntryUpsert(
            String entryId,
            @Size(max = 128) String clientEntryKey,
            @NotBlank @Size(max = 20000) String content) {}

    public record JournalPatch(
            @NotNull @Min(0) Long expectedVersion,
            @Size(max = 100) List<@NotNull @Valid EntryUpsert> upsertEntries,
            @Size(max = 100) List<@NotBlank String> deleteEntryIds,
            @Size(max = 100) List<@NotBlank String> tagIds,
            String primaryTagId) {}

    public record ItemCreate(
            @NotBlank @Size(max = 255) String title,
            @NotBlank @Size(max = 20000) String content,
            @NotNull Integer displayOrder) {}

    public record ItemPatch(
            @NotNull @Min(0) Long expectedVersion,
            @NotBlank @Size(max = 255) String title,
            @NotBlank @Size(max = 20000) String content,
            @NotNull Integer displayOrder) {}

    public record Selection(
            @NotNull @Min(0) Long expectedVersion,
            @NotNull @Size(max = 10) List<@NotBlank String> entryIds) {}

    /** 职场人格盲盒：每题一个选项，形如 q01-a */
    public record PersonalityAnswers(
            @NotEmpty @Size(max = 12) List<@NotBlank @Size(max = 16) String> optionIds) {}

    /** 上级对日志的留言；去除首尾空白后 1-500 字 */
    public record JournalComment(@NotBlank @Size(max = 500) String content) {}

    /** AI 塔罗屋：问题可为空；问题文字会发送给第三方模型 */
    public record TarotDraw(@Size(max = 100) String question) {}
}
