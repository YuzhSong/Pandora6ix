package com.pandora6ix.app.data

import java.net.URLEncoder
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.encodeToString

@Serializable
data class CustomerCapabilities(val canAssignCustomer: Boolean = false, val canViewAll: Boolean = false, val canViewSubordinates: Boolean = false)

@Serializable
data class CustomerSummary(val id: String, val name: String, val ownerUserId: String? = null,
    val ownerName: String? = null, val membershipTier: String? = null, val serviceInstruction: String? = null,
    val ownerExpiresAt: String? = null, val isMember: Boolean? = null, val sourceCustomerId: String? = null)

@Serializable
data class CustomerPage(val items: List<CustomerSummary> = emptyList(), val nextCursor: String? = null,
    val totalCount: Long? = null, val totalPages: Int? = null)

@Serializable
data class CustomerProfile(val id: String, val name: String, val version: Long = 0,
    val ownerUserId: String? = null, val ownerName: String? = null, val customerType: String? = null,
    val source: String? = null, val visibleFields: List<String> = emptyList(),
    val serviceInstruction: String? = null, val details: JsonObject = JsonObject(emptyMap()), val ownerExpiresAt: String? = null)

@Serializable
data class CustomerContactCommand(val expectedVersion: Long, val ownerUserId: String?, val visibleFields: List<String>,
    val serviceInstruction: String? = null, val ownerExpiresAt: String? = null)

@Serializable
data class CustomerCreateCommand(val name: String, val customerType: String, val source: String,
    val sourceCustomerId: String, val details: JsonObject)

@Serializable
data class CustomerRecordPage(val items: List<JsonObject> = emptyList(), val nextCursor: String? = null)

@Serializable
data class CustomerTaskAssignmentDto(val customerId: String, val expectedCustomerVersion: Long,
    val ownerUserId: String, val visibleFields: List<String>, val serviceInstruction: String? = null)

fun customerScopes(capabilities: CustomerCapabilities): List<Pair<String, String>> = buildList {
    if (capabilities.canViewAll) add("all" to "全部客户")
    add("mine" to "我负责的客户")
    if (capabilities.canViewSubordinates) add("subordinates" to "下属负责的客户")
}

class CustomerRepository(private val api: ApiClient) {
    private fun encode(value: String) = URLEncoder.encode(value, "UTF-8")
    suspend fun capabilities(): CustomerCapabilities = api.get("/crm/customer-capabilities", CustomerCapabilities.serializer())
    suspend fun directory(ownership: String): List<CustomerSummary> {
        val customers = linkedMapOf<String, CustomerSummary>()
        val cursors = mutableSetOf<String>()
        var cursor: String? = null
        do {
            val query = cursor?.let { "&cursor=${encode(it)}" }.orEmpty()
            val page = api.get("/crm/customers?ownership=${encode(ownership)}&limit=10$query", CustomerPage.serializer())
            page.items.forEach { customers[it.id] = it }
            cursor = page.nextCursor
            check(cursor == null || cursors.add(cursor)) { "Repeated customer cursor" }
        } while (cursor != null)
        return customers.values.toList()
    }
    suspend fun profile(id: String): CustomerProfile = api.get("/crm/customers/${encode(id)}", CustomerProfile.serializer())
    suspend fun assign(id: String, command: CustomerContactCommand): CustomerProfile =
        api.patch("/crm/customers/${encode(id)}/owner", api.json.encodeToString(command), CustomerProfile.serializer())
    suspend fun create(command: CustomerCreateCommand): CustomerProfile =
        api.post("/crm/customers", api.json.encodeToString(command), CustomerProfile.serializer())
    suspend fun records(id: String, section: String, cursor: String? = null): CustomerRecordPage =
        api.get("/crm/customers/${encode(id)}/$section?limit=20" + (cursor?.let { "&cursor=${encode(it)}" } ?: ""), CustomerRecordPage.serializer())
    suspend fun timeline(id: String, type: String, cursor: String?): CustomerRecordPage =
        api.get("/crm/customers/${encode(id)}/timeline?limit=20&type=${encode(type)}" +
            (cursor?.let { "&cursor=${encode(it)}" } ?: ""), CustomerRecordPage.serializer())
    suspend fun serviceRecord(id: String, type: String, recordId: String): JsonObject =
        api.get("/crm/customers/${encode(id)}/service-records/${encode(type)}/${encode(recordId)}", JsonObject.serializer())
}

val customerGrantOptions: List<Pair<String, String>> = listOf(
    "records:followups" to "客户跟进", "records:activities" to "活动记录", "records:entitlements" to "会员权益及服务记录",
    "customerType" to "客户类型", "source" to "客户来源", "contactName" to "联系人", "phone" to "手机号", "email" to "邮箱",
    "membershipNumber" to "会员编号", "isMember" to "是否为会员", "membershipExpiresOn" to "会员到期日",
) + listOf("收货人", "收货地址", "会员备注", "会员权益已省金额", "活动参与次数", "未中奖次数", "订单编号", "交易单号", "商品信息", "订单金额", "实付金额", "订单状态", "下单时间", "支付状态", "快递公司", "快递单号").map { "mall:$it" to it }
