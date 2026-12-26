package com.pandora6ix.app.ui.crm

import com.pandora6ix.app.data.CustomerProfile
import com.pandora6ix.app.data.CustomerTaskAssignmentDto
import com.pandora6ix.app.data.TaskDraftDto
import org.junit.Assert.*
import org.junit.Test

class CustomerAssignmentStateTest {
    @Test fun ownerCanBeSelectedBeforeAnyRecipientsAndCannotBeToggledOff() {
        val manual = toggleCustomerTaskRecipient(emptyList(), "owner", "owner")
        assertEquals(listOf("owner"), customerTaskRecipientIds(manual, "owner"))
    }

    @Test fun replacingOwnerRetainsManualCollaboratorsAndDeduplicates() {
        val manual = listOf("collaborator", "new-owner")
        assertEquals(listOf("old-owner", "collaborator", "new-owner"), customerTaskRecipientIds(manual, "old-owner"))
        assertEquals(listOf("new-owner", "collaborator"), customerTaskRecipientIds(manual, "new-owner"))
        assertEquals(manual, customerTaskRecipientIds(manual, null))
    }

    @Test fun collaboratorsCanBeAddedAndRemovedWhileOwnerRemainsPinned() {
        val added = toggleCustomerTaskRecipient(emptyList(), "other", "owner")
        assertEquals(listOf("owner", "other"), customerTaskRecipientIds(added, "owner"))
        assertEquals(listOf("owner"), customerTaskRecipientIds(toggleCustomerTaskRecipient(added, "other", "owner"), "owner"))
    }

    @Test fun manuallyAddedCollaboratorIsRetainedWhenOwnerReleased() {
        val manual = restoreManualTaskRecipients(listOf("other", "owner", "owner"), "owner")
        assertEquals(listOf("owner", "other"), customerTaskRecipientIds(manual, "owner"))
        assertEquals(listOf("other"), customerTaskRecipientIds(manual, null))
    }

    @Test fun assignedProfileRestoresCurrentOwnerWithoutPrefillingServiceInstructions() {
        val value = CustomerTaskAssignmentDto("customer", -1, "", emptyList())
        val profile = CustomerProfile("customer", "Customer", version = 4,
            ownerUserId = "previous-owner", visibleFields = listOf("phone"), serviceInstruction = "Old instructions")
        val hydrated = hydrateCustomerAssignment(value, profile)
        assertEquals(4L, hydrated.expectedCustomerVersion)
        assertEquals("previous-owner", hydrated.ownerUserId)
        assertNull(hydrated.serviceInstruction)
        assertEquals(listOf("phone"), hydrated.visibleFields)
    }

    @Test fun refreshUsesExistingOwnerAndPreservesEnteredInstructionsAndGrants() {
        val value = CustomerTaskAssignmentDto("customer", 3, "chosen", listOf("email"), "My instructions")
        val profile = CustomerProfile("customer", "Customer", version = 4,
            ownerUserId = "old", visibleFields = listOf("phone"), serviceInstruction = "Old instructions")
        assertEquals(value.copy(expectedCustomerVersion = 4, ownerUserId = "old"), hydrateCustomerAssignment(value, profile))
    }

    @Test fun unassignedCustomerKeepsTheManuallyChosenSingleOwner() {
        val value = CustomerTaskAssignmentDto("customer", 3, "chosen", listOf("email"))
        val profile = CustomerProfile("customer", "Customer", version = 4)
        assertEquals(value.copy(expectedCustomerVersion = 4), hydrateCustomerAssignment(value, profile))
    }

    @Test fun openingTaskStripsDraftCustomerAndAutomaticOwnerButPreservesOtherContent() {
        val draft = TaskDraftDto("DELEGATED", "拜访", "会议资料", false, "2099-01-01", "2099-01-01",
            540, 600, 3, listOf("拜访客户"), listOf("owner", "other"),
            customerAssignment = CustomerTaskAssignmentDto("customer", 1, "owner", listOf("phone"), "服务要求"))
        val fresh = taskDraftWithoutCustomer(draft)!!
        assertNull(fresh.customerAssignment)
        assertEquals(listOf("other"), fresh.recipientIds)
        assertEquals(draft.copy(customerAssignment = null, recipientIds = listOf("other")), fresh)
        assertEquals(draft.customerAssignment?.customerId, "customer")
        assertNull(taskDraftWithoutCustomer(null))
    }
}
