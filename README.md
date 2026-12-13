# AkStory

AkStory 是一款用 Kotlin 和 Jetpack Compose 开发的 Android 应用。你可以查看不同城市的天气，离线读书，收藏技术文章，也可以在实验室里拖动时间轴，观察自定义 View 的绘制过程。

支持 Android 7.0 及以上版本，提供简体中文和英文界面。手动选择城市即可查看天气，无需登录或授予定位权限。

[功能体验](#功能体验) · [快速运行](#快速运行) · [项目架构](#项目架构) · [数据与隐私](#数据与隐私) · [构建与测试](#构建与测试)

## 功能体验

### 多城市天气

首次打开默认显示北京。点底部加号添加城市，左右滑动或轻触底部圆点即可切换。打开城市列表可以调整顺序、删除城市，或在 °C 和 °F 之间切换。应用会记住上次查看的城市。

**想看一场夜雨？** 点温度下方的天气描述，在预览条里选「下雨」，再点左侧日月图标切换到「夜晚」。雨滴落在卡片上沿会溅起水花，玻璃表面的水珠短暂停留后沿着水痕滑落。换成「降雪」，卡片上沿会覆上一层薄雪。

预览支持晴、多云、阴、雾、毛毛雨、下雨、阵雨、降雪和雷暴，光照可在晨曦、白天、晚霞和夜晚之间切换。预览期间保留当前城市的实况和预报数值，点关闭或返回即可恢复实况画面。

| 想做什么 | 操作 |
| --- | --- |
| 刷新天气 | 在页面顶部下拉，松手刷新当前城市。左上角可切换全屏。 |
| 查看未来天气 | 横滑小时栏查看未来 24 小时，向下滚动查看 10 日预报。 |
| 对比不同日期 | 点小时、日期或指标卡展开详情，切换日期和指标，沿曲线拖动读取逐时数值。虚线表示今天已过去的时段，断点表示缺测。 |
| 查看日照和月相 | 日照卡显示下一次日出或日落，详情可比较每天的日照时长。月相卡提供照明比例、月出月落和下次满月时间。 |

### 本地书架

从底部「阅读」进入书架。空书架提供一篇三章试读短文，点开即可体验翻页、检索和书签。图书按最近阅读时间排序，再次打开会回到上次读到的位置。

- **导入单本** 在书架首页点「＋ → 导入图书」，或进入某个书架文件夹后点加号，把新书直接放进去。重复导入会打开已有副本。
- **导入文件夹** 在书架首页点「＋ → 导入文件夹」，通过系统选择器选定目录。目录及其子目录里的新书会集中放入一个同名书架文件夹，同名分组会合并。导入只执行一次，再次导入会跳过内容相同的书，保留之前的归类和进度。停止导入会保留已成功添加的书。结束后可查看新增、重复、跳过和失败的数量。
- **整理书架** 点图书右侧「… → 移至文件夹」，或长按一本书进入多选。可选已有文件夹、新建文件夹或移回书架首页。首页搜索覆盖所有文件夹，进入分组后只搜索该组。点文件夹右侧的「…」可以重命名或解散分组，解散后图书回到首页。
- **阅读中整理** 轻点正文中央，点顶部文件夹图标即可移动当前图书。书签和阅读位置跟随图书保存。所有归类操作仅修改书架，不会移动、重命名或删除设备中的源文件。

| 格式 | 阅读方式 |
| --- | --- |
| EPUB 2/3、FB2、DOCX | 按正文顺序重新排版，保留可识别的章节标题和常见内嵌图片。复杂表格、样式和固定版式可能简化。 |
| TXT、Markdown、HTML | TXT 支持 UTF-8、带字节序标记的 UTF-16 和 GBK / GB18030。网页按静态正文显示，外部图片和脚本不会加载。 |
| MOBI、AZW、AZW3 | 支持未加密且使用原始或 PalmDOC 压缩的线性正文。暂不支持 HUFF/CDIC 压缩、KFX 和 DRM 保护，复杂 Kindle 排版可能简化。 |
| PDF、CBZ | 保持原页面，双击图片打开放大视图，支持双指缩放和平移。CBZ 按图片文件名的自然顺序排列。 |

- **翻页** 轻点右侧前进一页，轻点左侧返回。拖动时纸面跟随手指卷起，拖回原处可取消。轻点中央打开菜单，在「翻页」中切换仿真、平移和上下滚动。底部仅显示只读百分比。
- **全文搜索** 打开菜单后点右上角放大镜，输入关键词，点结果跳到原文并高亮。Android 15 及以上支持搜索 PDF 文字层。扫描件和图片漫画暂不支持文字识别。
- **书签** 点右上角书签图标记录当前位置。底部「书签」可按摘录定位或删除，「目录」可跳转章节或指定页。
- **排版** 调整字体、字号、行距、边距和文字颜色，或导入 TTF、OTF 字体。阅读背景包含素白、暖纸、豆绿、夜读，以及远山、潮汐和星夜三张插画，也可选自己的照片。

单本文件上限 256 MB，自选字体或背景上限 32 MB。为控制内存，正文、单章与解压后的插图另有[处理上限](core/books/src/main/java/com/jldaii/akstory/core/books/BookDecoder.kt)。密码保护的文件需换用可直接读取的版本。

### 技术文章、实验室与设置

点按底部玻璃导航栏的图标，或拖动选中区域并松手，即可切换页面。

- **阅读 → 技术文章** 收录玩 Android 的技术文章。滑到列表底部自动加载下一页，失败时可以重试。收藏保存在本地，刷新列表后依然保留。点文章可在浏览器中打开原文。
- **实验室** 内置 10 个交互演示，包括折纸翻页、图片缩放、浮动标签和刻度仪表。支持中英文搜索和收藏，还可以拖动时间轴逐帧观察动画。
- **我的** 可查看演示统计和更新记录，也可手动刷新目录。进入「设置」，拖动日月滑块切换浅色、深色或自动主题。自动模式跟随系统外观，应用语言可选跟随系统、简体中文或 English。

## 快速运行

安装 **JDK 21** 和 **Android SDK Platform 37.2**。默认配置可直接访问天气和文章接口，无需申请 API 密钥。

- 在 Android Studio 中，打开项目根目录，将 Gradle JDK 设为 21，完成同步后运行 `app`。
- 在命令行中，将 `JAVA_HOME` 指向 JDK 21，`ANDROID_HOME` 指向 Android SDK 根目录，然后执行以下命令。

```sh
git clone https://github.com/jldaii/AkStory.git
cd AkStory
./gradlew :app:assembleDebug
```

调试包生成在 `app/build/outputs/apk/debug/app-debug.apk`。连接测试设备或启动模拟器后，可用 `./gradlew :app:installDebug` 直接安装。Windows 下将 `./gradlew` 换成 `gradlew.bat`。

项目使用 [Kotlin 2.5.0 和 Android Gradle Plugin 9.4.1](gradle/libs.versions.toml)，通过 [Gradle Wrapper](gradle/wrapper/gradle-wrapper.properties) 固定 Gradle 9.9.4。最低支持 API 24，目标版本为 API 37。

## 项目架构

工程采用单 Activity、Navigation 3 和 Hilt。页面通过 [StateViewModel](core/architecture/src/main/java/com/jldaii/akstory/core/architecture/StateViewModel.kt) 接收用户操作，用只读 `StateFlow` 暴露界面状态。各功能模块通过领域接口读写数据，由应用层协调跨页导航。

### 从一次天气刷新读懂数据流

1. 用户下拉 [天气页](feature/weather/src/main/java/com/jldaii/akstory/feature/weather/WeatherScreen.kt)，页面把当前城市 ID 随 `WeatherAction.Refresh` 交给 [WeatherViewModel](feature/weather/src/main/java/com/jldaii/akstory/feature/weather/WeatherViewModel.kt)。
2. ViewModel 通过 [WeatherRepository](domain/src/main/java/com/jldaii/akstory/domain/ContentRepositories.kt) 发起刷新。每次最多并行刷新两座城市，同一城市的请求完成前会忽略重复刷新。
3. [WeatherStore](data/src/main/java/com/jldaii/akstory/data/WeatherStore.kt) 并行获取预报和空气质量。即使空气质量接口超时，预报仍可按城市 ID 写入 Room。
4. Room 通过 Flow 发出更新，ViewModel 更新页面状态。即使用户在请求途中切到另一座城市，返回的数据也只会更新原城市的缓存。

### 模块分工

| 模块 | 职责 |
| --- | --- |
| [`:app`](app) | 组装应用、[导航路由](app/src/main/java/com/jldaii/akstory/AkNavigation.kt)、主题、语言和后台任务工厂。 |
| [`:feature:weather`](feature/weather)、[`:feature:articles`](feature/articles) | 多城市天气、预报详情、文章分页与收藏。 |
| [`:feature:reader`](feature/reader)、[`:core:books`](core/books) | 阅读界面、分页与翻页手势、全文搜索，以及独立的格式解析和 PDF 隔离渲染。 |
| [`:feature:home`](feature/home)、[`:feature:dashboard`](feature/dashboard) | 实验室目录、演示详情和动画时间轴。 |
| [`:feature:notifications`](feature/notifications)、[`:feature:profile`](feature/profile) | 实验室更新记录、个人页、设置与关于页面。 |
| [`:core:architecture`](core/architecture)、[`:core:designsystem`](core/designsystem) | 状态管理、生命周期订阅、Material 3 主题、玻璃效果、图标和 Coil 图片加载。 |
| [`:core:model`](core/model)、[`:core:common`](core/common) | 纯 Kotlin 业务模型、协程取消与错误处理。 |
| [`:domain`](domain)、[`:data`](data) | 领域层定义仓库接口和用例，数据层实现接口，负责数据转换、缓存与 [Hilt 绑定](data/src/main/java/com/jldaii/akstory/data/DataModule.kt)。 |
| [`:core:network`](core/network)、[`:sync`](sync) | 使用 Retrofit、OkHttp 和 Kotlin Serialization 访问接口，用 WorkManager 初始化和更新实验室目录。 |
| [`:core:database`](core/database)、[`:core:datastore`](core/datastore) | Room 3 数据库与[迁移快照](core/database/schemas)、Paging 3 目录查询、DataStore 偏好存储。 |
| [`:customView`](customView) | 独立的自绘 View、Drawable 和动画估值器。 |

### 界面实现

- **分页与卷页** [分页器](feature/reader/src/main/java/com/jldaii/akstory/feature/reader/PageLayout.kt)按字体和视口测量可见行，以段落和字符偏移定位。[翻页动画](feature/reader/src/main/java/com/jldaii/akstory/feature/reader/PaperTurn.kt)复用页面图层，按纸面弯曲程度绘制正面、纸背与投影。

- **天气动效** [天空与云层](feature/weather/src/main/java/com/jldaii/akstory/feature/weather/Atmosphere.kt)随[城市当地时间](feature/weather/src/main/java/com/jldaii/akstory/feature/weather/SolarTime.kt)和日出日落变化。[雨雪粒子](feature/weather/src/main/java/com/jldaii/akstory/feature/weather/Precipitation.kt)与[卡片水花](feature/weather/src/main/java/com/jldaii/akstory/feature/weather/WeatherGlass.kt)共用动画时钟，风向决定雨线倾角。切到后台后暂停动画。
- **玻璃导航** [公共玻璃组件](core/designsystem/src/main/java/com/jldaii/akstory/core/designsystem/Glass.kt)在 Android 12 及以上模糊背后的内容，Android 13 及以上使用 AGSL 绘制边缘折射。Android 7 至 11 使用半透明渐变、高光与阴影。
- **Compose 与 XML 混用** [演示页](feature/dashboard/src/main/java/com/jldaii/akstory/feature/dashboard/DemoScreen.kt)通过 `AndroidViewBinding` 加载[浮动标签布局](feature/dashboard/src/main/res/layout/demo_label.xml)，通过 `AndroidView` 嵌入自绘控件。

<details>
<summary>如何新增一个功能模块</summary>

1. 在 `:core:model` 定义共享模型，在 `:domain` 声明仓库接口和用例。把接口实现和 Hilt 绑定放入 `:data`。修改已发布的数据库结构时一并添加迁移和测试。
2. 参考[天气模块](feature/weather/build.gradle)创建功能模块，在 [settings.gradle](settings.gradle) 注册，通过 [feature.gradle](gradle/feature.gradle) 引入公共依赖。功能模块之间保持独立，页面通过回调请求导航。
3. 在 `:app` 接入模块和路由，跨页传递稳定 ID。为方法和属性编写 KDoc，主构造属性可用 `@property` 注明用途、单位和约束。
4. 同步维护 `values` 下的英文资源与 `values-zh` 下的中文资源，运行 `./gradlew checkProject` 检查模块依赖和翻译。

</details>

## 数据与隐私

应用内的「我的 → 设置 → 关于 AkStory」提供数据来源、第三方框架与技术、权限与隐私说明，离线也可查看。

| 功能 | 数据来源与处理方式 |
| --- | --- |
| 城市和天气 | [城市检索](https://open-meteo.com/en/docs/geocoding-api)基于 [GeoNames](https://www.geonames.org/)。输入至少两个字符后发送关键词和语言。[Open-Meteo 预报](https://open-meteo.com/en/docs)使用所选城市的坐标，时间按当地时区显示。 |
| 空气质量 | [Open-Meteo 空气质量接口](https://open-meteo.com/en/docs/air-quality-api)提供哥白尼大气监测服务（CAMS ENSEMBLE）的模型估算，页面采用美国 AQI 标准。 |
| 日月与温度 | 日出日落取自预报。[commons-suncalc](https://shredzone.org/maven/commons-suncalc/) 在设备上估算月相、月出月落和民用曙暮光。平均高低温按本次预报期内的逐日数据计算。 |
| 本地图书 | 通过系统选择器读取用户选定的文件或目录树，不保存目录访问授权。图书副本、文件夹归类、书签、阅读进度和自选素材保存在不参与系统备份的应用私有目录。全文搜索在设备上完成。移除图书会删除副本、进度和书签，原始文件保留。 |
| 技术文章 | [玩 Android](https://www.wanandroid.com/blog/show/2) 提供文章列表，应用保存摘要和收藏。切换界面语言后，原文保留来源语言。 |
| 实验室 | [双语目录](data/src/main/assets/catalog.json)和演示随应用提供，支持离线搜索和体验。 |

**离线与刷新** 每座城市独立缓存最近一次成功的预报。启动应用、切换城市或回到前台时，若缓存已满 15 分钟或预报不足 10 天，应用会尝试更新。刷新失败时仍可查看上次的天气。首次获取预报和搜索全球城市需要联网。

**权限与存储** [应用清单](app/src/main/AndroidManifest.xml)声明 `INTERNET` 和 `ACCESS_NETWORK_STATE`，分别用于联网和检查网络状态。WorkManager 使用系统权限调度目录更新。城市、预报和收藏保存在 Room，移除城市会清除对应预报。主题和温度单位存入 DataStore，语言由 Android 或 AppCompat 管理。系统可能根据设备设置备份应用数据。

**数据署名** 天气数据由 Open-Meteo 提供，按 [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) 标注来源。应用会换算单位、翻译天气代码并绘制图表。公共免费接口面向非商业用途，商业使用请查阅 [Open-Meteo 使用条款](https://open-meteo.com/en/terms)。

<details>
<summary>可选配置与旧系统兼容</summary>

- **自定义实验室目录** 构建时传入 `-PAKSTORY_BASE_URL=https://example.org/akstory/`，将示例地址换成以 `/` 结尾的 HTTPS 地址。手动刷新会请求该路径下的 `catalog.json`。远端数组可更新已有编号的部分条目，字段或封面地址校验失败时沿用原目录，更新成功后保留收藏。
- **HTTPS 兼容** API 24–33 仅为 Open-Meteo 的预报、空气质量和地名检索域名补充 [ISRG Root X1 和 X2](app/src/main/res/raw/isrg_roots.pem)。Android 14 起使用系统信任库。更新[网络配置](app/src/main/res/xml/network_security_config.xml)时可对照[官方证书](https://letsencrypt.org/certificates/)核验指纹和有效期。
- **编译兼容** Android 模块使用 AGP 内置 Kotlin，JVM 模块使用 Kotlin JVM 插件。[应用构建脚本](app/build.gradle)为 API 24 和 25 回填 `java.time`，并单独对齐 Hilt 聚合处理器的 Kotlin 元数据版本。[Gradle 配置](gradle.properties)关闭 KSP 增量处理，避免多模块类路径变化导致快照不一致。

</details>

## 构建与测试

在仓库根目录运行以下命令。设备测试需要连接一台测试设备或启动一个模拟器。

| 命令 | 用途 |
| --- | --- |
| `./gradlew checkProject` | 按[项目规则](gradle/verification.gradle)检查模块依赖方向、中英文资源键、格式化参数和数组长度。 |
| `./gradlew test lint` | 运行本地单元测试和 Android Lint。 |
| `./gradlew :core:books:testDebugUnitTest :feature:reader:testDebugUnitTest` | 验证导入、编码、文档顺序、手势阈值和跨段检索。 |
| `./gradlew :app:connectedDebugAndroidTest` | 运行[应用交互测试](app/src/androidTest/java/com/jldaii/akstory/AkStoryFlowTest.kt)。 |
| `./gradlew :core:database:connectedDebugAndroidTest` | 运行[数据库设备测试](core/database/src/androidTest)。 |
| `./gradlew :app:assembleRelease` | 构建 Release APK。配置[发布签名](#发布签名)后，安装包位于 `app/build/outputs/apk/release/app-release.apk`。 |
| `./gradlew :app:bundleRelease` | 构建应用包，使用同一份发布签名配置，输出到 `app/build/outputs/bundle/release/app-release.aab`。 |
| `./gradlew :app:signingReport` | 查看各构建类型的密钥库、别名和证书指纹。 |

### 发布签名

发布配置使用相对项目根目录的路径。已配置的项目直接执行 `./gradlew :app:assembleRelease` 即可。

1. 将原有的 PKCS12 密钥库放在项目内的 `signing/akstory-release.p12`。换电脑时需要安全迁移原密钥库和密码，保留原签名才能覆盖安装已有正式版。
2. 将根目录的 [keystore.properties.example](keystore.properties.example) 复制为 `keystore.properties`，确认 `storeFile`、`storeType` 和 `keyAlias` 与实际密钥库一致。
3. 密钥库与私钥使用同一密码。构建时优先读取环境变量 `AKSTORY_SIGNING_PASSWORD`。在 macOS 上未设置该变量时，自动从钥匙串读取，服务名对应 `keychainService`，账户名对应 `keyAlias`。在 CI 中通过密钥管理功能注入环境变量，避免把密码写进项目。

本地配置和私钥库已由 Git 忽略。可用[公开证书](signing/akstory-release.pem)核对发布签名。全新检出没有 `keystore.properties` 时，Debug 照常使用调试签名，Release APK 为 `app-release-unsigned.apk`。已有配置但缺少密钥或密码时，Release 构建会报错。
