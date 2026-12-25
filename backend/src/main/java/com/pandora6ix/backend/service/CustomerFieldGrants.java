package com.pandora6ix.backend.service;

import com.pandora6ix.backend.api.BusinessException;
import java.util.*;

final class CustomerFieldGrants {
    static final List<String> MALL = List.of("序号", "用户名称", "会员到期日", "会员备注", "会员权益已省金额", "活动参与次数", "未中奖次数",
            "订单编号", "收货人", "手机号", "收货地址", "交易单号", "快递公司", "快递单号", "商品信息", "订单金额", "实付金额", "订单状态", "下单时间", "支付状态");
    static final Set<String> PROFILE = Set.of("contactName", "phone", "email", "membershipNumber", "isMember", "membershipTier", "membershipStatus", "membershipExpiresOn", "source");

    // Import columns are not automatically grantable. Shipping and profile phones are independent.
    static final Set<String> ORDER = Set.of("订单编号", "收货人", "手机号", "收货地址", "交易单号", "快递公司",
            "快递单号", "商品信息", "订单金额", "实付金额", "本单已省金额", "订单状态", "下单时间", "支付状态");

    static boolean supported(String field) {
        return field != null && (PROFILE.contains(field) || field.equals("records:followups")
                || field.equals("records:entitlements") || field.startsWith("mall:") && ORDER.contains(field.substring(5)));
    }

    static List<String> validate(List<String> fields) {
        if (fields == null) return List.of();
        if (fields.size() > 40 || fields.stream().anyMatch(f -> !supported(f)))
            throw BusinessException.invalid("客户授权字段无效。");
        return fields.stream().map(field -> Set.of("membershipTier", "membershipStatus").contains(field) ? "isMember" : field).distinct().sorted().toList();
    }

    static List<Map<String,String>> records(List<Map<String,String>> records) {
        if (records == null) return null;
        if (records.size() > 100) throw BusinessException.invalid("每位客户一次最多导入 100 条商城订单。");
        int size = 0;
        for (var row : records) {
            if (row == null) throw BusinessException.invalid("商城订单无效。");
            for (var item : row.entrySet()) {
                if (!MALL.contains(item.getKey()) || item.getValue() == null || item.getValue().length() > 4000)
                    throw BusinessException.invalid("商城字段无效或超过 4000 字符。");
                size += item.getValue().length();
            }
        }
        if (size > 150000) throw BusinessException.invalid("客户商城资料过大，请拆分导入。");
        return records;
    }
}
