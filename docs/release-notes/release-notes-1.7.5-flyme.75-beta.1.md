# FlymeDuo 1.7.5-flyme.75-beta.1

这是面向 Flyme Android 16 的测试版。请重点验证双卡切换和 5G-A 回落。尚未在小米高通底包的 Flyme 移植系统上进行实网验证。

## 功能添加

- 自动识别 5G-A 时，除 Android 显示信息外，还会参考默认数据卡的 Flyme NR CA 状态。
- 小米高通移植包可在 LSPosed 加选「电话服务」（`com.android.phone`）。模块只读取高通图标状态，结合本卡蜂窝数据注册和 NR 连接状态判断，不写入基带或系统通信框架。

## 功能修复

- 去掉了不区分 SIM 卡的全局判断。切卡后忽略旧回调，高通图标回到基础网络时撤销模块添加的 A。
- 修复双卡信号重复堆叠、上排圆点越界、圆环底部点不到和胶囊长文本相互遮挡的问题。
- 切换显示方式或排除区域时，同步恢复原厂网络图标，减少残留。

## 功能变更

- 在首页「显示与网络」打开「5G-A 显示」。自动和手动互斥，两项关闭时跟随系统。手动模式只把已有的 5G 标签显示为 5GA。
- 改善小窗口下的设置面板高度，补齐英文生效范围选项。环外组件仍按 .74 的策略隐藏。

---

**安装与验证**

1. 覆盖安装 APK，保留「系统界面」（`com.android.systemui`）作用域。只需基础识别时可以不选电话服务。
2. 在 LSPosed 中重启系统界面作用域。新勾选电话服务时建议在没有通话时正常重启手机。部分移植包直接杀掉 SystemUI 会导致手势失效。
3. 选择自动识别，关闭手动显示。先观察 5G 与 5GA 来回切换，再切换上网卡，确认标签跟随当前卡。复现异常时请注明机型、系统版本、作用域和触发步骤，分享日志前请去除个人信息。

**识别限制**　如果移植框架已将 RAT 30 映射为 UNKNOWN，且缺少有效注册信息或原厂 5G 标签，本版无法恢复丢失的无线数据。5GA 图标也不能证明正在进行多载波传输。

参考[酷安原帖](https://www.coolapk.com/feed/75795193?s=NTY1MmQ3ZjMxZDg3ODFnNmIyZjU2NzN6a1675)、[Ajie2006 的分析](https://github.com/Ajie2006/xiaomi-dsu-port-5ga-fix/blob/main/docs/Radio-Differences.md)和 [HyperDuo](https://github.com/yixing233/HyperDuo)。感谢知秋提供的 Flyme 适配参考。[本版源码](https://github.com/leyodr9000/FlymeDuo/tree/v1.7.5-flyme.75-beta.1)
