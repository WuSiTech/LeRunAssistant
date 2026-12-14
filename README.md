# 乐跑助手 · LeRunAssistant

安卓跑步数据模拟工具的**源码片段**：只保留地图绘制、路线存取、离线地图解析等中性模块，用于界面结构与地图实现的研究。

> 作者：[b站-天罗山处](https://space.bilibili.com/) · 本软件永久免费，无任何收费版本

---

## 内容

| 文件 | 作用 |
| --- | --- |
| `source/java/.../DrawActivity.java` | 路线绘制页（内置 WebView 地图） |
| `source/java/.../RouteStore.java` | 路线存取 |
| `source/java/.../Geo.java` | 坐标转换与几何 |
| `source/java/.../TileFetch.java` | 地图瓦片抓取与缓存 |
| `source/java/.../OsmPbf.java` | 离线地图数据解析 |
| `source/java/.../Perms.java` | 运行时权限申请 |
| `source/java/.../DisclaimerActivity.java` | 免责声明页 |
| `source/java/.../ApkProvider.java` | 应用内 APK 分享 |
| `source/AndroidManifest.xml`、`source/build.sh` | 清单与构建脚本 |

## 已移除

| 类别 | 说明 |
| --- | --- |
| 内核提权与注入 | 载荷调度、KASLR 扫描、frida 注入、su 调用 |
| 协议签名与上报 | 签名算法、AES 加解密、轨迹生成、记录提交 |
| 登录态与账号 | 读取官方 App 私有数据、手机号/验证码登录 |
| 打卡与自动执行 | 打卡点解析、自动打卡、自动跟随、后台保活 |
| 密钥与凭据 | 主密钥份额、协议盐、AES 密钥/IV、接口白名单、签名口令 |
| 日志与注释 | 全部注释、`android.util.Log`、日志导出实现 |

因此这份源码**不完整、不能直接编译**，剩余文件仍有对已删除类的引用。

## 安装包

本仓库不再分发安装包。

## 免责声明

> 仅供代码阅读与结构研究。禁止用于代跑、刷单、转售、二次分发，或任何绕过平台校验、未经授权访问他人数据的行为。
>
> 作者：b站-天罗山处
