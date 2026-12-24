package com.pandora6ix.app.ui.crm

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import com.pandora6ix.app.data.CustomerSummary
import com.pandora6ix.app.data.CustomerProfile
import com.pandora6ix.app.ui.components.*
import com.pandora6ix.app.ui.theme.*
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** CRM actions retain an outline even on pale backgrounds and follow cartoon outlines. */
@Composable
internal fun CrmAction(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    icon: ImageVector? = null, primary: Boolean = false, destructive: Boolean = false,
    enabled: Boolean = true,
) {
    val c = PandoraTheme.colors
    val cartoon = LocalAppTheme.current.art != null
    val borderColor = when {
        !enabled -> c.divider
        destructive -> c.error
        cartoon -> c.cardBorder
        primary -> c.primary
        else -> c.inputBorder
    }
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.defaultMinSize(minHeight = PandoraDimensions.touchTarget),
        enabled = enabled,
        shape = PandoraShapes.medium,
        border = BorderStroke(if (cartoon) PandoraDimensions.focusWidth else PandoraDimensions.borderWidth, borderColor),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (primary) c.primary else c.panelSurface,
            contentColor = when { destructive -> c.error; primary -> c.textOnPrimary; else -> c.primary },
            disabledContainerColor = c.neutralContainer,
            disabledContentColor = c.textDisabled,
        ),
        contentPadding = PaddingValues(horizontal = PandoraSpacing.space12, vertical = PandoraSpacing.space12),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(PandoraSpacing.space8), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) Icon(icon, null, Modifier.size(PandoraDimensions.iconSmall))
            Text(text, style = PandoraTypography.labelLarge)
        }
    }
}

@Composable
fun LinkedCustomerButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    CrmAction("查看关联客户", onClick, modifier.fillMaxWidth(), Icons.Default.ContactPage)
}

@Composable
internal fun CrmChoice(
    label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, compact: Boolean = false,
    labelStyle: TextStyle = PandoraTypography.labelLarge,
) {
    val c = PandoraTheme.colors
    Surface(
        modifier = modifier.defaultMinSize(minHeight = PandoraDimensions.touchTarget)
            .selectable(selected, role = Role.Tab, onClick = onClick),
        color = if (selected) c.primaryContainer else c.panelSurface,
        contentColor = if (selected) c.textPrimary else c.textSecondary,
        shape = PandoraShapes.medium,
        border = if (selected && LocalAppTheme.current.art == null) BorderStroke(PandoraDimensions.focusWidth, c.primary)
            else BorderStroke(if (LocalAppTheme.current.art != null) PandoraDimensions.focusWidth else PandoraDimensions.borderWidth,
                if (LocalAppTheme.current.art != null) c.cardBorder else c.inputBorder),
    ) {
        val padding = if (compact) PaddingValues(horizontal = PandoraSpacing.space8, vertical = PandoraSpacing.space4)
            else PaddingValues(PandoraSpacing.space12)
        Row(Modifier.padding(padding),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PandoraSpacing.space8)) {
            if (selected && !compact) Icon(Icons.Default.Check, null, Modifier.size(PandoraDimensions.iconSmall), tint = c.primary)
            Text(label, style = labelStyle)
        }
    }
}

@Composable
internal fun CrmSelectionRow(label: String, selected: Boolean, radio: Boolean, onClick: () -> Unit) {
    val c = PandoraTheme.colors
    val selection = if (radio) Modifier.selectable(selected, role = Role.RadioButton, onClick = onClick)
        else Modifier.toggleable(selected, role = Role.Checkbox, onValueChange = { onClick() })
    Surface(
        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = PandoraDimensions.textFieldMinHeight).then(selection),
        shape = PandoraShapes.medium,
        color = if (selected) c.primaryContainer else c.panelSurface,
        contentColor = c.textPrimary,
        border = if (selected && LocalAppTheme.current.art == null) BorderStroke(PandoraDimensions.focusWidth, c.primary)
            else BorderStroke(if (LocalAppTheme.current.art != null) PandoraDimensions.focusWidth else PandoraDimensions.borderWidth,
                if (LocalAppTheme.current.art != null) c.cardBorder else c.inputBorder),
    ) {
        Row(Modifier.padding(PandoraSpacing.space12), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PandoraSpacing.space12)) {
            if (radio) RadioButton(selected, onClick = null, colors = RadioButtonDefaults.colors(selectedColor = c.primary, unselectedColor = c.inputBorder))
            else Checkbox(selected, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = c.primary, uncheckedColor = c.inputBorder, checkmarkColor = c.textOnPrimary))
            Text(label, Modifier.weight(1f), style = PandoraTypography.bodyMedium)
        }
    }
}

/** 二级客户页与公司页共享当前主题；春日只在预览选择，不覆盖账号偏好。 */
@Composable
internal fun CustomerPageFrame(content: @Composable ColumnScope.() -> Unit) {
    val c = PandoraTheme.colors
    val art = LocalAppTheme.current.art
    Box(Modifier.fillMaxSize().background(c.appBackground)) {
        art?.let {
            Image(painterResource(it.scene), contentDescription = null,
                modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter),
                contentScale = ContentScale.FillWidth, alpha = 0.35f)
        }
        Column(Modifier.fillMaxSize(), content = content)
    }
}

@Composable
internal fun CustomerSummaryCard(customer: CustomerSummary, onClick: () -> Unit, onAllocate: (() -> Unit)? = null) {
    PandoraPanel(Modifier.fillMaxWidth().testTag("customer-card-${customer.id}"), tone = PandoraPanelTone.White,
        contentPadding = PaddingValues(horizontal = PandoraSpacing.space12, vertical = PandoraSpacing.space4)) {
        CustomerSummaryRow(customer, onClick, onAllocate)
    }
}

@Composable
private fun CustomerSummaryRow(customer: CustomerSummary, onClick: () -> Unit, onAllocate: (() -> Unit)? = null) {
    val c = PandoraTheme.colors
    val expiry = customer.ownerExpiresAt?.let { raw ->
        runCatching { java.time.OffsetDateTime.parse(raw).atZoneSameInstant(java.time.ZoneId.of("Asia/Shanghai")).toLocalDate() }.getOrNull()
    }
    val subtitle = listOfNotNull(
        customer.isMember?.let { if (it) "会员" else "非会员" },
        // 管理员行的单个有效期来自旧主联系人镜像，不是多员工授权的总有效期。
        if (onAllocate == null) expiry?.let { "可跟进至 $it" } else null,
    ).joinToString(" · ")
    Row(Modifier.fillMaxWidth().padding(start = PandoraSpacing.space4),
        verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).heightIn(min = PandoraDimensions.touchTarget)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = PandoraSpacing.space12, horizontal = PandoraSpacing.space4),
            horizontalArrangement = Arrangement.spacedBy(PandoraSpacing.space8),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(PandoraDimensions.avatarSmall).background(c.primaryContainer, PandoraShapes.circle),
                contentAlignment = Alignment.Center) {
                Icon(Icons.Default.PersonOutline, null, Modifier.size(PandoraDimensions.iconSmall), tint = c.primary)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(PandoraSpacing.space2)) {
                Text(customer.name, style = PandoraTypography.bodyLarge, color = c.textPrimary,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (subtitle.isNotBlank()) Text(subtitle, style = PandoraTypography.caption, color = c.textSecondary)
            }
            if (onAllocate == null) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null,
                Modifier.size(PandoraDimensions.iconSmall), tint = c.textSecondary)
        }
        if (onAllocate != null) PandoraButton("跟进权限", onAllocate,
            variant = PandoraButtonVariant.Text, size = PandoraButtonSize.Compact)
    }
}

@Composable
internal fun CrmSectionTitle(title: String) {
    Text(title, Modifier.semantics { heading() }, style = PandoraTypography.titleSmall, color = PandoraTheme.colors.textPrimary)
}

@Composable
internal fun CustomerProfileHeader(profile: CustomerProfile, fields: (@Composable () -> Unit)? = null) {
    val c = PandoraTheme.colors
    PandoraPanel(Modifier.fillMaxWidth(), tone = PandoraPanelTone.White) {
        Column(verticalArrangement = Arrangement.spacedBy(PandoraSpacing.space8)) {
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PandoraSpacing.space12)) {
                Box(Modifier.size(PandoraDimensions.avatarList).background(c.primaryContainer, PandoraShapes.circle),
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.PersonOutline, null, tint = c.primary)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(PandoraSpacing.space2)) {
                    Text(profile.name, style = PandoraTypography.titleMedium, color = c.textPrimary)
                    val member = (profile.details["isMember"] as? JsonPrimitive)?.contentOrNull
                    val type = when (profile.customerType) { "PERSONAL" -> "个人客户"; "ENTERPRISE" -> "企业客户"; else -> null }
                    val meta = listOfNotNull(type, member?.let { if (it == "true") "会员" else "非会员" }).joinToString(" · ")
                    if (meta.isNotBlank()) Text(meta, style = PandoraTypography.bodyMedium, color = c.textSecondary)
                }
            }
            profile.serviceInstruction?.takeIf { it.isNotBlank() }?.let {
                PandoraDivider()
                Text("服务说明", style = PandoraTypography.labelLarge, color = c.textSecondary)
                Text(it, style = PandoraTypography.bodyMedium)
            }
            fields?.invoke()
        }
    }
}

@Composable
internal fun CrmStatePanel(message: String, loading: Boolean = false, onRetry: (() -> Unit)? = null) {
    val c = PandoraTheme.colors
    PandoraPanel(Modifier.fillMaxWidth(), tone = PandoraPanelTone.White) {
        Column(Modifier.fillMaxWidth().padding(vertical = PandoraSpacing.space16), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(PandoraSpacing.space16)) {
            if (loading) CircularProgressIndicator(color = c.primary)
            else Icon(if (onRetry == null) Icons.Default.FolderOpen else Icons.Default.CloudOff, null, Modifier.size(PandoraDimensions.avatarMedium), tint = c.primary)
            Text(message, style = PandoraTypography.bodyMedium, color = c.textSecondary)
            if (onRetry != null) CrmAction("重试", onRetry, icon = Icons.Default.Refresh)
        }
    }
}

@Composable
internal fun CrmPagination(page: Int, canPrevious: Boolean, canNext: Boolean, onPrevious: () -> Unit, onNext: () -> Unit, totalPages: Int? = null) {
    if (!canPrevious && !canNext) return
    val c = PandoraTheme.colors
    Column(Modifier.fillMaxWidth()) {
        PandoraDivider()
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically) {
            PandoraIconButton(Icons.AutoMirrored.Filled.ArrowBack, "上一页", onPrevious, enabled = canPrevious)
            Text(if (totalPages != null) "$page / $totalPages" else "第 $page 页",
                style = PandoraTypography.caption, color = c.textSecondary)
            PandoraIconButton(Icons.AutoMirrored.Filled.ArrowForward, "下一页", onNext, enabled = canNext)
        }
    }
}
