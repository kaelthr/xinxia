# 信匣

把手机通知保存成本地归档的 Android 应用，适合打游戏、全屏看视频时错过消息后回来看。

版本：1.0.0

## 功能

- 通知归档、搜索、按 App / 分类筛选
- 置顶规则、垃圾消息过滤
- 自动识别待办、手动添加待办
- AI 总结、AI 搜索、AI 分类（需自行配置兼容 OpenAI 的接口）
- 明暗主题、启动动画、玻璃风格弹窗
- 本地存储，无账号、无云端同步

## 文档

- [使用说明](使用说明.md)
- [更新日志](更新日志.md)

## 构建

环境要求：

- JDK 17
- Android SDK：platform android-35、build-tools 35.0.0
- 设置 `ANDROID_HOME` 或 `ANDROID_SDK_ROOT` 指向 Android SDK

```bash
python 构建/build.py
```

构建脚本位于 `构建/build.py`，输出到 `发布/`。签名密钥在 `签名/`，不会提交到仓库。
