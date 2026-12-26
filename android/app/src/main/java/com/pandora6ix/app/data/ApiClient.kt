package com.pandora6ix.app.data

import android.util.Log
import com.pandora6ix.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

/** 字段级校验错误（422）：fieldErrors 为 {field, message} 数组 */
@Serializable
data class FieldError(
    val field: String = "",
    val message: String = ""
)

/** 业务错误：携带 HTTP 状态、error.code/message/fieldErrors 与 requestId（供排查，不含敏感信息） */
class ApiException(
    val httpStatus: Int,
    val code: String?,
    override val message: String,
    val fieldErrors: List<FieldError> = emptyList(),
    val requestId: String? = null,
    /** 409 DAILY_JOURNAL_EXISTS 时返回：当日已有日报的 journalId，用于并入同一篇继续补充 */
    val existingJournalId: String? = null
) : IOException(message) {

    /** 面向用户的中文提示：已知错误码优先，其次按 HTTP 状态；不暴露英文原文与状态码 */
    fun friendlyMessage(): String = when (code) {
        "INVALID_CREDENTIALS" -> "企业域、登录名或密码不正确"
        "RESOURCE_NOT_FOUND" -> "内容不存在或已被移除"
        "CRM_DUPLICATE_CUSTOMERS" -> message.ifBlank { "客户资料重复，请核对手机号、邮箱和来源客户编号" }
        "VERSION_CONFLICT" -> "内容已被修改，请刷新后重试"
        "REVIEW_NOT_PENDING" -> "该申请已被处理，请查看最新结果"
        "REVIEW_CONTEXT_CHANGED" -> "审批环境已变化，请刷新后重试"
        "IDEMPOTENCY_CONFLICT" -> "操作已提交，请勿重复操作"
        "DAILY_JOURNAL_EXISTS" -> "今日日报已存在"
        "JOURNAL_EDIT_WINDOW_EXPIRED" -> "日志创建已满 24 小时，不能再修改或删除"
        "JOURNAL_DATE_OUT_OF_RANGE" -> "只能填写公司时区今天、昨天和前天的日志"
        // 任务时间等业务校验：字段级错误优先，其次按服务端英文原因给出人话
        "VALIDATION_FAILED" -> when {
            fieldErrors.isNotEmpty() -> fieldMessage(fieldErrors.first())
            message.contains("must be after start") -> "同一天的任务，结束时间必须晚于开始时间"
            message.contains("must not precede") -> "结束日期不能早于开始日期"
            message.contains("strict HH:mm") -> "开始与结束时间需精确到分钟（HH:mm）"
            message.contains("ALL_DAY") -> "全天任务不填写具体时间"
            else -> if (message.isBlank()) "输入内容有误，请检查后重试" else message
        }
        // 创建/编辑任务的流程策略拦截：账号未配置直属上级、上级不是有效审批人
        "WORKFLOW_POLICY_UNCONFIRMED" -> when {
            message.contains("direct-supervisor") -> "你的账号未配置直属上级，请联系管理员配置后再提交"
            message.contains("reviewer") -> "你的直属上级不是有效审批人，请联系管理员确认审批关系"
            else -> "流程策略未确认，请联系管理员"
        }
        else -> when (httpStatus) {
            400 -> "请求内容有误，请检查后重试"
            401 -> "登录已过期，请重新登录"
            403 -> "没有权限执行此操作"
            404 -> "内容不存在或已被移除"
            409 -> "操作冲突，请刷新后重试"
            422 -> fieldErrors.firstOrNull()?.let(::fieldMessage) ?: "输入内容有误，请检查后重试"
            in 500..599 -> "服务暂时不可用，请稍后重试"
            else -> "操作失败，请稍后重试"
        }
    }
}

/** 字段级校验错误的中文提示：能识别的字段给出人话，其余保留字段名便于排查 */
private fun fieldMessage(error: FieldError): String = when (error.field) {
    "startDate" -> "请选择开始日期"
    "endDate" -> "请选择结束日期"
    "kind" -> "请选择任务类型"
    "timeKind" -> "请选择全天或指定时间"
    "priorityLevel" -> "请选择重要程度"
    "title" -> "请填写任务名称"
    else -> if (error.message.isBlank()) "输入内容有误，请检查后重试" else "${error.field}：${error.message}"
}

/** 会话失效（带 token 的请求返回 401）：调用方应回到登录页，不得自动重试或回退 MockData */
class SessionExpiredException : IOException("会话已过期，请重新登录")

object ApiContract {
    @Serializable
    data class ErrorDetail(
        val code: String? = null,
        val message: String = "",
        val fieldErrors: List<FieldError> = emptyList(),
        val existingJournalId: String? = null
    )

    @Serializable
    data class ErrorBody(val error: ErrorDetail = ErrorDetail())
}

/**
 * 统一 API 客户端：
 * - 基址来自 BuildConfig.API_BASE_URL
 * - 自动附带 Authorization: Bearer <token>
 * - 成功解析 {data, requestId}；错误解析 error.code/message/fieldErrors
 * - 带 token 的请求收到 401：清理会话、回调 onSessionExpired、抛 SessionExpiredException
 *   （登录等未携带 token 的请求 401 按普通业务错误处理，如密码错误）
 */
class ApiClient(private val session: SessionStore, private val baseUrl: String = BuildConfig.API_BASE_URL) {

    val json: Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = false
        // 服务端会把可空列直接输出为 null（如 completion request 的 taskId/decidedByUserId），
        // 而 decodeFromJsonElement 不会把 null 当作缺省；coerceInputValues 让非空且有默认值的字段回落到默认值
        coerceInputValues = true
    }

    /** 401 会话失效回调（由应用层注册，用于回到登录页） */
    var onSessionExpired: (() -> Unit)? = null

    private val http: OkHttpClient = OkHttpClient.Builder().build()
    // 启动认证不可无限等待 DNS/连接/响应；超时由恢复页提供显式重试。
    private val sessionHttp: OkHttpClient = http.newBuilder()
        .callTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
        .build()

    /** AI 生成接口：后端总预算 40 秒，读超时放宽到 45 秒；其余请求保持默认超时 */
    private val slowHttp: OkHttpClient = http.newBuilder()
        .readTimeout(45, java.util.concurrent.TimeUnit.SECONDS)
        .callTimeout(50, java.util.concurrent.TimeUnit.SECONDS)
        .build()

    suspend fun <T> get(path: String, dataSerializer: DeserializationStrategy<T>): T =
        call("GET", path, null, null, dataSerializer)

    suspend fun <T> getSessionProfile(dataSerializer: DeserializationStrategy<T>): T =
        call("GET", "/me", null, null, dataSerializer, sessionHttp)

    suspend fun <T> post(path: String, body: String? = null, dataSerializer: DeserializationStrategy<T>): T =
        call("POST", path, body, null, dataSerializer)

    suspend fun <T> patch(path: String, body: String, dataSerializer: DeserializationStrategy<T>): T =
        call("PATCH", path, body, null, dataSerializer)

    suspend fun <T> delete(path: String, dataSerializer: DeserializationStrategy<T>): T =
        call("DELETE", path, null, null, dataSerializer)

    suspend fun <T> put(path: String, body: String, dataSerializer: DeserializationStrategy<T>): T =
        call("PUT", path, body, null, dataSerializer)

    /** 长耗时读取/生成（AI 探索馆），使用 [slowHttp] */
    suspend fun <T> getSlow(path: String, dataSerializer: DeserializationStrategy<T>): T =
        call("GET", path, null, null, dataSerializer, slowHttp)

    suspend fun <T> postSlow(path: String, body: String? = null, dataSerializer: DeserializationStrategy<T>): T =
        call("POST", path, body, null, dataSerializer, slowHttp)

    /** 携带 Idempotency-Key 的非幂等命令；同一动作重试必须复用原键，新动作用新键 */
    suspend fun <T> postIdempotent(
        path: String,
        body: String,
        idempotencyKey: String,
        dataSerializer: DeserializationStrategy<T>
    ): T = call("POST", path, body, idempotencyKey, dataSerializer)

    /** 无 data 返回体的命令（如 204 的退出/改密） */
    suspend fun postEmpty(path: String, body: String? = null) {
        call("POST", path, body, null, Unit.serializer())
    }

    /**
     * 二进制读取（用户头像）：不套 {data, requestId} 信封。
     * 404 表示未设置头像，返回 null；401 按会话失效处理。
     */
    suspend fun getBytes(path: String): ByteArray? = withContext(Dispatchers.IO) {
        val tokenAtRequest = session.token
        val builder = Request.Builder().url(baseUrl + path).header("X-Client-Source", "ANDROID")
        tokenAtRequest?.let { builder.header("Authorization", "Bearer $it") }
        http.newCall(builder.build()).execute().use { resp ->
            if (session.token != tokenAtRequest) throw SessionExpiredException()
            when {
                resp.code == 404 -> null
                resp.code == 401 && tokenAtRequest != null -> {
                    if (session.expireIfCurrent(tokenAtRequest)) onSessionExpired?.invoke()
                    throw SessionExpiredException()
                }
                !resp.isSuccessful -> throw ApiException(resp.code, null, "请求失败（HTTP ${resp.code}）")
                else -> resp.body?.bytes()
            }
        }
    }

    private suspend fun <T> call(
        method: String,
        path: String,
        body: String?,
        idempotencyKey: String?,
        dataSerializer: DeserializationStrategy<T>,
        client: OkHttpClient = http
    ): T = withContext(Dispatchers.IO) {
        val tokenAtRequest = session.token
        val builder = Request.Builder().header("X-Client-Source", "ANDROID")
            .url(baseUrl + path)
            .method(method, (body ?: if (method in setOf("POST", "PUT", "PATCH")) "" else null)
                ?.toRequestBody("application/json".toMediaType()))
        tokenAtRequest?.let { builder.header("Authorization", "Bearer $it") }
        idempotencyKey?.let { builder.header("Idempotency-Key", it) }
        client.newCall(builder.build()).execute().use { resp ->
            // A previous account's in-flight response must never update the new account's UI.
            if (session.token != tokenAtRequest) throw SessionExpiredException()
            val text = resp.body?.string().orEmpty()
            when {
                resp.code == 401 && tokenAtRequest != null -> {
                    // A revoked token may still have in-flight reads while password login is renewed.
                    // Fail those reads without tearing down the renewal or another account's session.
                    if (session.expireIfCurrent(tokenAtRequest, ignoreRenewal = path == "/me/password")) {
                        onSessionExpired?.invoke()
                    }
                    throw SessionExpiredException()
                }
                resp.isSuccessful -> {
                    if (text.isBlank()) {
                        @Suppress("UNCHECKED_CAST")
                        Unit as T
                    } else {
                        try {
                            val root = json.parseToJsonElement(text).jsonObject
                            val requestId = (root["requestId"] as? JsonPrimitive)?.content
                            val data = root["data"] ?: throw ApiException(
                                resp.code, null, "响应缺少 data 字段", requestId = requestId
                            )
                            json.decodeFromJsonElement(dataSerializer, data)
                        } catch (e: Exception) {
                            // 响应解析失败时记录方法、路径与截断后的响应体（不含鉴权信息），便于在 Logcat 定位契约不一致
                            Log.w("Pandora6ix", "响应解析失败: $method $path http=${resp.code} body=${text.take(512)}", e)
                            throw e
                        }
                    }
                }
                else -> throw parseError(resp.code, text)
            }
        }
    }

    private fun parseError(status: Int, text: String): ApiException {
        val detail = runCatching {
            json.decodeFromString(ApiContract.ErrorBody.serializer(), text).error
        }.getOrNull()
        val requestId = runCatching {
            (json.parseToJsonElement(text).jsonObject["requestId"] as? JsonPrimitive)?.content
        }.getOrNull()
        return ApiException(
            httpStatus = status,
            code = detail?.code,
            message = detail?.message?.takeIf { it.isNotBlank() } ?: "请求失败（HTTP $status）",
            fieldErrors = detail?.fieldErrors ?: emptyList(),
            requestId = requestId,
            existingJournalId = detail?.existingJournalId
        )
    }
}
