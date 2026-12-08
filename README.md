# 知了

> **Crisy-Oli 维护版 · Cross-Version（开发分支）**
>
> 本分支在原 `shatyuka/Zhiliao` 基础上维护。当前重点支持知乎 **11.16.0 (41605)** / **11.18.0 (41812)**，并增加对未来混淆更新的容错机制。
> **CI 构建通过 ≠ 31 项功能实机验证通过**。目前仍须在真实 Android + LSPosed 环境完成逐项验收。
> 该版本不是原作者发布的正式版本，使用前请备份原模块设置。

## 当前维护版下载与兼容检查

- [维护分支](https://github.com/Crisy-Oli/Zhiliao/tree/dev/cross-version-11.18)
- [GitHub Actions 自动构建](https://github.com/Crisy-Oli/Zhiliao/actions/workflows/AndroidCI.yml)：选择最新成功的 `dev/cross-version-11.18` 运行，下载 Artifact，解压获取签名 APK
- [正式的静态兼容性说明与证明界限](docs/compatibility/cross-version-invariants.md)
- [按 Bug 编号维护的回归测试与验收门槛](docs/compatibility/quality-gates.md)

### 本地验证

```bash
# JVM 属性测试（旧版依赖真实 Android 的 HookTest 不会冒充单测通过）
./gradlew testDebugUnitTest

# 编译、资源和 native 依赖检查
./gradlew assembleRelease

# 不用反编译全部 APK，直接按 DEX 类、方法和字段做结构检查
python3 scripts/check_host_apk.py "知乎-11.18.0(41812).apk"
python3 scripts/audit_hook_anchors.py "知乎-11.18.0(41812).apk" --baseline "知乎-11.16.0(41605).apk" --json

# 不变量与结构回归检查
python3 scripts/check_source_invariants.py
```

**版本兼容策略：** 已知签名先精确查找，混淆类型采用有限候选 + 结构匹配。单个可选类缺失时只影响对应 Hook，不再令所有 Hook 初始化失败；不确定返回类型时安全跳过，避免引入闪退。仍不能保证每次知乎升级都无需补丁。

### 性能和代码规模

当前已消除“下一个回答按钮”功能对全局 `View.setVisibility()`、`ViewGroup.addView()` 的拦截，并对启动初始化、WebView、过滤列表和清理 I/O 进行优化。具体收益应以同机型相同知乎版本的冷启动/P95、帧耗时、内存和耗电对照测试报告为准。**未测得整体 100 倍加速，也未达到删除 50% 代码的目标；不能以简化代码为由删掉尚未验收的功能。**


知乎去广告Xposed模块

[![Chat](https://img.shields.io/badge/Telegram-Chat-blue.svg?logo=telegram)](https://t.me/joinchat/OibCWxbdCMkJ2fG8J1DpQQ)
[![Subscribe](https://img.shields.io/badge/Telegram-Subscribe-blue.svg?logo=telegram)](https://t.me/zhiliao)
[![Download](https://img.shields.io/github/v/release/shatyuka/Zhiliao?label=Download)](https://github.com/shatyuka/Zhiliao/releases/latest)
[![Stars](https://img.shields.io/github/stars/shatyuka/Zhiliao?label=Stars)](https://github.com/shatyuka/Zhiliao)
[![License](https://img.shields.io/github/license/shatyuka/Zhiliao?label=License)](https://choosealicense.com/licenses/gpl-3.0/)

## 功能

- 广告
  - 去启动页广告
  - 去信息流广告
  - 去回答列表广告
  - 去评论广告
  - 去分享广告
  - 去回答底部广告
  - 去搜索广告
- 其他
  - 过滤视频
  - 过滤文章
  - 去信息流会员推荐
  - 去回答圈子
  - 去商品推荐
  - 去相关搜索
  - 去关键字搜索
  - 直接打开外部链接
  - 禁止切换色彩模式
  - 显示卡片类别
  - 状态栏沉浸
  - 禁止进入全屏模式
  - 解锁第三方登录
- 界面净化
  - 移除直播按钮
  - 不显示小红点
  - 隐藏会员卡片
  - 隐藏热点通知
  - 精简文章页面
  - 隐藏置顶热门
  - 隐藏混合卡片
- 导航栏
  - 隐藏会员按钮
  - 隐藏视频按钮
  - 隐藏关注按钮
  - 隐藏发布按钮
  - 隐藏发现按钮
  - 禁用活动主题
  - 隐藏导航栏突起
- 左右划
  - 左右划切换回答
  - 移除下一个回答按钮
- 自定义过滤
- 注入JS脚本
- 清理临时文件

## 帮助
[Github Wiki](https://github.com/shatyuka/Zhiliao/wiki)

## 下载
[Github Release](https://github.com/shatyuka/Zhiliao/releases/latest)

[Xposed Repo](https://repo.xposed.info/module/com.shatyuka.zhiliao)

[蓝奏云](https://wwa.lanzoux.com/b00tscbwd) 密码:1hax

## License

This project is licensed under the [GNU General Public Licence, version 3](https://choosealicense.com/licenses/gpl-3.0/).
