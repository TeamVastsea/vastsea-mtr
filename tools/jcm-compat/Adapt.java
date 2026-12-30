import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;

public final class Adapt {
  private static final String RAIL_MIXIN = "com/lx862/jcm/mixin/mtrpatch/RenderRailsMixin.class";
  private static final String RELOCATED_RAIL_MIXIN = "com/lx862/jcm/mixin/modded/mtrpatch/RenderRailsMixin.class";
  private static final String INJECT = "Lorg/spongepowered/asm/mixin/injection/Inject;";
  private static final String UPSTREAM_TARGET = "lambda$renderRailStats$24";
  private static final String VASTSEA_TARGET = "lambda$renderRailStats$23";

  public static void main(String[] args) throws Exception {
    if (args.length != 3) {
      throw new IllegalArgumentException("Expected input.jar output.jar upstream-license.txt");
    }
    try (var in = new ZipFile(args[0])) {
      var railMixin = in.getEntry(RAIL_MIXIN);
      if (railMixin == null) {
        railMixin = in.getEntry(RELOCATED_RAIL_MIXIN);
      }
      if (railMixin == null) {
        throw new IllegalArgumentException("JCM rail rendering mixin is missing");
      }
      var railMixinName = railMixin.getName();
      byte[] patchedMixin;
      try (var stream = in.getInputStream(railMixin)) {
        patchedMixin = retargetRailStats(stream.readAllBytes());
      }

      try (var out = new ZipOutputStream(Files.newOutputStream(Path.of(args[1])))) {
        var entries = in.entries();
        while (entries.hasMoreElements()) {
          var entry = entries.nextElement();
          var name = entry.getName();
          if (name.matches("META-INF/[^/]+\\.(SF|RSA|DSA|EC)")) {
            throw new IllegalArgumentException("Signed JCM JARs require a separate compatibility review");
          }
          out.putNextEntry(new ZipEntry(name));
          if (name.equals(railMixinName)) {
            out.write(patchedMixin);
          } else {
            try (var stream = in.getInputStream(entry)) {
              stream.transferTo(out);
            }
          }
          out.closeEntry();
        }
        out.putNextEntry(new ZipEntry("META-INF/LICENSE-JCM"));
        Files.copy(Path.of(args[2]), out);
        out.closeEntry();
      }
    }
  }

  static byte[] retargetRailStats(byte[] bytes) {
    var mixin = new ClassNode();
    new ClassReader(bytes).accept(mixin, 0);
    int replacements = 0;
    for (var method : mixin.methods) {
      if (method.visibleAnnotations == null) {
        continue;
      }
      for (var annotation : method.visibleAnnotations) {
        if (!INJECT.equals(annotation.desc) || annotation.values == null) {
          continue;
        }
        for (int i = 0; i < annotation.values.size(); i += 2) {
          if (!"method".equals(annotation.values.get(i))) {
            continue;
          }
          @SuppressWarnings("unchecked")
          var targets = (List<String>) annotation.values.get(i + 1);
          for (int j = 0; j < targets.size(); j++) {
            if (UPSTREAM_TARGET.equals(targets.get(j))) {
              targets.set(j, VASTSEA_TARGET);
              replacements++;
            }
          }
        }
      }
    }
    if (replacements != 1) {
      throw new IllegalArgumentException(
          "Expected one JCM rail statistics injection target, found " + replacements);
    }
    var writer = new ClassWriter(0);
    mixin.accept(writer);
    return writer.toByteArray();
  }
}
