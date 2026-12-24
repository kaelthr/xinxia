package com.kaelthr.xinxia;

public class CategoryClassifier {
    public static final String OTHER = "其他";
    public static final String CODE = "验证码";
    public static final String EXPRESS = "快递";
    public static final String BILL = "账单";
    public static final String WORK = "工作";
    public static final String SOCIAL = "社交";

    public static String classify(String title, String text) {
        String s = ((title == null ? "" : title) + " " + (text == null ? "" : text)).toLowerCase();
        if (containsAny(s, "验证码", "校验码", "动态码", "验证编号", "verification code")) {
            return CODE;
        }
        if (containsAny(s, "快递", "包裹", "取件", "驿站", "物流", "签收", "派送", "丰巢")) {
            return EXPRESS;
        }
        if (containsAny(s, "账单", "支付", "扣款", "消费", "退款", "转账", "余额", "还款", "付款", "出账")) {
            return BILL;
        }
        if (containsAny(s, "会议", "开会", "老板", "同事", "加班", "项目", "报告", "deadline", "汇报", "客户")) {
            return WORK;
        }
        if (containsAny(s, "周末", "吃饭", "在吗", "晚安", "想你", "约吗", "生日", "聚", "哈哈", "想你")) {
            return SOCIAL;
        }
        return OTHER;
    }

    private static boolean containsAny(String s, String... words) {
        for (String w : words) {
            if (s.contains(w)) {
                return true;
            }
        }
        return false;
    }
}
