# Vastsea JCM 兼容包

这个工具为带有 OBJ GPU 实例化补丁的 Vastsea MTR 构建 Forge 1.20.1 兼容版 JCM。它以 JCM 的官方发行 JAR 为输入，只调整轨道统计的 Mixin 注入目标。

GitHub Actions 每天北京时间 10:19 检查 JCM 的最新稳定版，也支持手动运行。它校验上游 JAR 的 SHA-256，把上游许可证放入兼容包，并发布 `Vastsea-JCM-forge-<版本>+1.20.1-r2.jar` 和校验文件。若上游版本缺少 Forge 1.20.1 发行包，工作流跳过发布。若适配所需的字节码结构发生变化，构建报错，需重新验证适配。

客户端只安装一个 JCM JAR。请用 `-r2` 兼容包替换官方 JCM。发布标签含适配修订号，工作流可以为同一上游版本发布新版兼容包。

本地构建需要 Java 17 或更高版本、`curl` 和 `shasum`。

```sh
./tools/jcm-compat/build.sh upstream-jcm.jar upstream-LICENSE Vastsea-JCM-forge-2.3.0+1.20.1-r2.jar
```

JCM 源码分支提供兼容版本后，可以移除本目录和 `.github/workflows/jcm-compat.yml`。
