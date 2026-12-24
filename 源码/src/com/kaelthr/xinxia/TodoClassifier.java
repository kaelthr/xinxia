package com.kaelthr.xinxia;

public class TodoClassifier {
    private static final String[] ACTION_WORDS = {
            "开会", "会议", "周会", "记得", "别忘了", "别迟到", "准备", "准备一下",
            "请确认", "确认一下", "确认考勤", "回复", "回复一下", "麻烦回复",
            "报告", "截止", "请提交", "提交报告", "提交材料", "提交申请", "提交作业", "提交表格",
            "请处理", "处理一下", "取件", "还款提醒", "提醒还款", "缴费",
            "预约挂号", "预约时间", "预约一下",
            "交作业", "交材料", "交报告", "上交", "带学生证", "面试"
    };

    public static boolean needsAction(String title, String text) {
        String s = ((title == null ? "" : title) + " " + (text == null ? "" : text)).toLowerCase();
        if (s.contains("验证码") || s.contains("校验码")) {
            return false;
        }
        for (String w : ACTION_WORDS) {
            if (s.contains(w)) {
                return true;
            }
        }
        return false;
    }
}
