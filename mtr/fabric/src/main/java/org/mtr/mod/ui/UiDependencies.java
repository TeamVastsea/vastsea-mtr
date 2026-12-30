package org.mtr.mod.ui;

import org.mtr.libraries.ui.dev.cel.expr.Expr;

import java.util.*;

/** CEL macro variables are local. Only free variables refer to snapshot or UI bindings. */
final class UiDependencies {
	static Set<String> collect(Expr expression, Set<String> variables) {
		final Set<String> paths = new TreeSet<>();
		visit(expression, variables, paths);
		return Collections.unmodifiableSet(paths);
	}

	private static String path(Expr expression) {
		if (expression.hasIdentExpr()) return expression.getIdentExpr().getName();
		if (!expression.hasSelectExpr()) return "";
		final String parent = path(expression.getSelectExpr().getOperand());
		return parent.isEmpty() ? "" : parent + "." + expression.getSelectExpr().getField();
	}

	private static void visit(Expr expression, Set<String> variables, Set<String> paths) {
		final String path = path(expression);
		if (!path.isEmpty() && variables.contains(path.split("\\.", 2)[0])) {
			paths.add(path);
			return;
		}
		switch (expression.getExprKindCase()) {
			case SELECT_EXPR:
				visit(expression.getSelectExpr().getOperand(), variables, paths);
				break;
			case CALL_EXPR:
				if (expression.getCallExpr().hasTarget()) visit(expression.getCallExpr().getTarget(), variables, paths);
				expression.getCallExpr().getArgsList().forEach(arg -> visit(arg, variables, paths));
				break;
			case LIST_EXPR:
				expression.getListExpr().getElementsList().forEach(arg -> visit(arg, variables, paths));
				break;
			case STRUCT_EXPR:
				expression.getStructExpr().getEntriesList().forEach(entry -> {
					if (entry.hasMapKey()) visit(entry.getMapKey(), variables, paths);
					visit(entry.getValue(), variables, paths);
				});
				break;
			case COMPREHENSION_EXPR:
				final Expr.Comprehension loop = expression.getComprehensionExpr();
				visit(loop.getIterRange(), variables, paths);
				visit(loop.getAccuInit(), variables, paths);
				final Set<String> local = new HashSet<>(variables);
				local.remove(loop.getIterVar());
				local.remove(loop.getIterVar2());
				local.remove(loop.getAccuVar());
				visit(loop.getLoopCondition(), local, paths);
				visit(loop.getLoopStep(), local, paths);
				visit(loop.getResult(), local, paths);
				break;
			default:
				break;
		}
	}

	static List<Object> values(Set<String> paths, Map<String, Object> scope) {
		final List<Object> values = new ArrayList<>();
		for (String path : paths) {
			Object value = scope;
			for (String part : path.split("\\.")) value = value instanceof Map ? ((Map<?, ?>) value).get(part) : null;
			values.add(value);
		}
		return values;
	}

	private UiDependencies() {}
}
