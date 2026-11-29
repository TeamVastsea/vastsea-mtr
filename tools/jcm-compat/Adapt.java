import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
public class Adapt implements Opcodes {
  static final String MATRIX = "Lorg/mtr/mod/render/StoredMatrixTransformations;";
  static final String POSITION = "Lorg/mtr/mod/render/PositionAndRotation;";
  static final String VEHICLE = "Lorg/mtr/mod/data/VehicleExtension;";
  static final String OLD = "(" + MATRIX + VEHICLE + "IIIZ)V";
  static final String NEW = "(" + MATRIX + "Z" + POSITION + "D" + VEHICLE + "IIIZ)V";
  private static int carHooks, bogieHooks, retargetedHooks, queueCalls;
  static final String INJECT = "Lorg/spongepowered/asm/mixin/injection/Inject;";
  public static void main(String[] args) throws Exception {
    if (args.length != 3)
      throw new IllegalArgumentException("Expected input.jar output.jar upstream-license.txt");
    try (ZipFile in = new ZipFile(args[0]);
        ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(Path.of(args[1])))) {
      for (var it = in.entries(); it.hasMoreElements();) {
        ZipEntry entry = it.nextElement();
        var path = entry.getName();
        byte[] bytes;
        try (var stream = in.getInputStream(entry)) {
          bytes = stream.readAllBytes();
        }
        if (path.matches("com/lx862/jcm/mixin/(mtrscripting|mtrpatch)/"
                         + "(RenderVehicles|RenderRails|VehicleResource)Mixin\\.class"))
          bytes = adapt(bytes);
        if (path.startsWith("com/lx862/") && path.endsWith(".class"))
          bytes = rendererQueue(bytes);
        if (path.matches("META-INF/[^/]+\\.(SF|RSA|DSA|EC)"))
          throw new IllegalArgumentException(
              "Signed JCM JARs require a separate compatibility review");
        out.putNextEntry(new ZipEntry(path));
        out.write(bytes);
        out.closeEntry();
      }
      out.putNextEntry(new ZipEntry("META-INF/LICENSE-JCM"));
      Files.copy(Path.of(args[2]), out);
      out.closeEntry();
    }
    if (carHooks != 2 || bogieHooks != 1 || retargetedHooks != 7 || queueCalls != 2) {
      Files.deleteIfExists(Path.of(args[1]));
      throw new IllegalArgumentException(String.format(
          "Unexpected JCM bytecode: car=%d bogie=%d injection targets=%d queue calls=%d", carHooks,
          bogieHooks, retargetedHooks, queueCalls));
    }
  }
  static byte[] rendererQueue(byte[] bytes) {
    ClassNode cls = new ClassNode();
    new ClassReader(bytes).accept(cls, 0);
    boolean changed = false;
    for (MethodNode method : cls.methods) {
      for (AbstractInsnNode insn : method.instructions) {
        if (!(insn instanceof MethodInsnNode call)
            || !call.owner.equals("org/mtr/mod/resource/OptimizedRendererWrapper")
            || !call.name.equals("queue") || !call.desc.endsWith(")V"))
          continue;
        call.desc = call.desc.substring(0, call.desc.length() - 1) + "Z";
        method.instructions.insert(call, new InsnNode(POP));
        changed = true;
        queueCalls++;
      }
    }
    if (!changed)
      return bytes;
    ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
    cls.accept(writer);
    return writer.toByteArray();
  }
  static String shift(String target) {
    return target.replace("queue" + OLD, "queue" + NEW)
        .replace("lambda$render$15", "lambda$render$16")
        .replace("lambda$render$12", "lambda$render$13")
        .replace("lambda$render$5", "lambda$render$6");
  }
  static byte[] adapt(byte[] bytes) {
    ClassNode cls = new ClassNode();
    new ClassReader(bytes).accept(cls, 0);
    List<MethodNode> additions = new ArrayList<>();
    for (MethodNode method : cls.methods) {
      if (method.visibleAnnotations == null)
        continue;
      for (AnnotationNode ann : new ArrayList<>(method.visibleAnnotations)) {
        if (!INJECT.equals(ann.desc))
          continue;
        for (int i = 0; i < ann.values.size(); i += 2)
          if ("method".equals(ann.values.get(i))) {
            @SuppressWarnings("unchecked")
            List<String> targets = (List<String>) ann.values.get(i + 1);
            targets.replaceAll(target -> {
              String updated = cls.name.endsWith("/RenderRailsMixin")
                  ? target.replace("lambda$renderRailStats$24", "lambda$renderRailStats$23")
                  : shift(target);
              if (!updated.equals(target))
                retargetedHooks++;
              return updated;
            });
          }
        boolean car = cls.name.endsWith("/VehicleResourceMixin")
            && method.desc.startsWith(OLD.substring(0, OLD.indexOf(')')));
        boolean bogie =
            method.name.equals("jsblock$drawBogieScript") && cls.name.contains("/mtrscripting/");
        if (!car && !bogie)
          continue;
        if (car)
          carHooks++;
        else
          bogieHooks++;
        String desc = car
            ? method.desc.replace(MATRIX + VEHICLE, MATRIX + "Z" + POSITION + "D" + VEHICLE)
            : method.desc.substring(0, method.desc.lastIndexOf(MATRIX)) + ")V";
        MethodNode wrapper =
            new MethodNode(method.access, method.name + "$compat", desc, null, null);
        wrapper.visibleAnnotations = new ArrayList<>(List.of(ann));
        method.visibleAnnotations.remove(ann);
        method.name +=
            cls.name.contains("/mtrscripting/") ? "$originalScripting" : "$originalPatch";
        wrapper.visitCode();
        if (car) {
          wrapper.visitVarInsn(ALOAD, 0);
          wrapper.visitVarInsn(ALOAD, 1);
          int slot = 6;
          for (Type t : Arrays.copyOfRange(Type.getArgumentTypes(method.desc), 1, 7)) {
            wrapper.visitVarInsn(t.getOpcode(ILOAD), slot);
            slot += t.getSize();
          }
        } else {
          int slot = 0;
          for (Type t : Type.getArgumentTypes(desc)) {
            wrapper.visitVarInsn(t.getOpcode(ILOAD), slot);
            slot += t.getSize();
          }
          Label nonnull = new Label(), done = new Label();
          wrapper.visitVarInsn(ALOAD, 0);
          wrapper.visitJumpInsn(IFNONNULL, nonnull);
          wrapper.visitInsn(ICONST_1);
          wrapper.visitJumpInsn(GOTO, done);
          wrapper.visitLabel(nonnull);
          wrapper.visitInsn(ICONST_0);
          wrapper.visitLabel(done);
          wrapper.visitVarInsn(ALOAD, slot - 1);
          wrapper.visitInsn(DCONST_0);
          wrapper.visitMethodInsn(INVOKESTATIC, "org/mtr/mod/render/RenderVehicles",
              "getStoredMatrixTransformations", "(Z" + POSITION + "D)" + MATRIX, false);
        }
        wrapper.visitMethodInsn(
            car ? INVOKESPECIAL : INVOKESTATIC, cls.name, method.name, method.desc, false);
        wrapper.visitInsn(RETURN);
        wrapper.visitMaxs(0, 0);
        wrapper.visitEnd();
        additions.add(wrapper);
      }
    }
    cls.methods.addAll(additions);
    var writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
    for (MethodNode wrapper : additions) {
      if ((wrapper.access & ACC_STATIC) == 0)
        continue;
      for (AbstractInsnNode insn : wrapper.instructions) {
        if (insn instanceof JumpInsnNode jump) {
          // Stack at the two join labels contains the original handler arguments.
          List<Object> locals = new ArrayList<>();
          for (Type t : Type.getArgumentTypes(wrapper.desc))
            locals.add(switch (t.getSort()) {
              case Type.BOOLEAN, Type.BYTE, Type.CHAR, Type.SHORT, Type.INT -> INTEGER;
              case Type.DOUBLE -> DOUBLE;
              case Type.LONG -> LONG;
              case Type.FLOAT -> FLOAT;
              default -> t.getInternalName();
            });
          List<Object> stack = new ArrayList<>(locals);
          if (jump.getOpcode() == GOTO)
            stack.add(INTEGER);
          wrapper.instructions.insert(jump.label,
              new FrameNode(
                  F_FULL, locals.size(), locals.toArray(), stack.size(), stack.toArray()));
        }
      }
    }
    cls.accept(writer);
    return writer.toByteArray();
  }
}
