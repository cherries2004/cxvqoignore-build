# CxvqoIgnore 1.2.0 (Persistent Regex Edition)

基于用户提供的 `cxvqoignore-1.2.0.jar` 反汇编还原并改造的 Fabric 客户端模组源码项目。

## 改动内容

1. **配置文件持久化** (`config/cxvqoignore-regexes.txt`)
   - UTF-8 编码（兼容 Windows 记事本生成的 UTF-8 BOM）。
   - 每行一条 Java 正则表达式，忽略空行和 `#` 注释行。
   - 写入采用同目录临时文件 + `ATOMIC_MOVE`（不支持原子移动时回退 `REPLACE_EXISTING`）。
2. **启动自动加载与首次初始化**
   - `CxvqoIgnore.onInitialize()` 和 `CxvqoIgnoreClient.onInitializeClient()` 调用 `CxvqoIgnoreRegexes.load()` / `ensureLoaded()`。
   - 文件不存在时自动创建 `config/` 目录与 `cxvqoignore-regexes.txt`，并写入以下 4 条默认规则：
     - `.*Server is outdated.*`
     - `.*The server's mod is outdated.*`
     - `.*不向JEI提供配方.*`
     - `.*Ignore the JEI/REI/EMI warning above if present.*`
   - 跳过重复规则和无效正则并记录 WARN 日志，不会导致游戏崩溃。
3. **命令联动与线程安全**
   - 保留 `/cxvqoignore enable | disable | addregex <regex> | removeregex <index> | listregex`。
   - `addregex` / `removeregex` 成功后立即写回磁盘，`addregex` 自动拦截重复规则。
   - 使用 `synchronized` 锁与快照遍历，保证线程安全。
   - 聊天过滤事件 `ClientReceiveMessageEvents.ALLOW_CHAT` 和 `ALLOW_GAME` 与原版完全一致。

> 注：原版 `CxvqoIgnoreRegexes` 静态块硬编码了两条作者个人规则 `(?:.*cxvqo.*)` 与 `(?:.*denisapain.*)`，已按需求替换为上述 4 条默认持久化规则。

## 编译方法（Windows）

### 前置条件

- **JDK 25**（原 JAR class 文件版本为 `69.0`，对应 Java 25）
- **Gradle 9.5+**（或使用 `gradle wrapper` 生成 wrapper）
- 可访问 `maven.fabricmc.net` 和 `maven.apache.org` 的网络环境

### 构建步骤

在项目根目录打开 PowerShell 或命令提示符：

```powershell
gradle build
```

编译成功后，将以下文件放入 Minecraft 客户端的 `mods` 目录即可：

```text
build\libs\cxvqoignore-1.2.0.jar
```

（请不要放入带 `-sources` 后缀的源码包。）

### 依赖版本（取自原 JAR `META-INF/MANIFEST.MF`）

- Minecraft: `26.3`
- Fabric Loader: `0.19.5`（运行时 `>=0.16.10`）
- Fabric Loom: `1.17.21`（插件 ID `net.fabricmc.fabric-loom`，`official` 映射，`splitEnvironmentSourceSets()`）
- Fabric API: `0.167.0+26.3`（运行时 `fabric-api: *`）
- Java: `25`（`fabric.mod.json` 声明 `>=21`）
