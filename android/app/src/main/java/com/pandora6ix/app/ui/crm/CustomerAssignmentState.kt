package com.pandora6ix.app.ui.crm

import com.pandora6ix.app.data.CustomerProfile
import com.pandora6ix.app.data.CustomerTaskAssignmentDto
import com.pandora6ix.app.data.TaskDraftDto

/** Keep manually selected collaborators separate from the owner imposed by the assignment. */
internal fun customerTaskRecipientIds(manualIds: List<String>, ownerId: String?): List<String> =
    (listOfNotNull(ownerId?.takeIf { it.isNotBlank() }) + manualIds).distinct()

internal fun toggleCustomerTaskRecipient(manualIds: List<String>, id: String, ownerId: String?): List<String> =
    when {
        id == ownerId -> manualIds
        id in manualIds -> manualIds - id
        else -> manualIds + id
    }

internal fun restoreManualTaskRecipients(recipientIds: List<String>, ownerId: String?): List<String> =
    recipientIds.filter { it != ownerId }.distinct()

/** Customer choice must be explicit on each new opening; keep unrelated draft contents. */
internal fun taskDraftWithoutCustomer(draft: TaskDraftDto?): TaskDraftDto? = draft?.copy(
    customerAssignment = null,
    recipientIds = restoreManualTaskRecipients(draft.recipientIds, draft.customerAssignment?.ownerUserId),
)

/** Use the customer's current owner, while keeping newly entered service instructions. */
internal fun hydrateCustomerAssignment(value: CustomerTaskAssignmentDto, profile: CustomerProfile): CustomerTaskAssignmentDto =
    value.copy(expectedCustomerVersion = profile.version,
        ownerUserId = profile.ownerUserId?.takeIf { it.isNotBlank() } ?: value.ownerUserId,
        visibleFields = if (value.expectedCustomerVersion < 0) profile.visibleFields else value.visibleFields)
