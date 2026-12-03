package com.scaffold.business.thingmodel.service;

import com.scaffold.common.exception.BusinessException;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 只允许物模型引用、运算符和白名单函数的安全公式解析器，不执行脚本或接收数字常量。 */
@Component
public class ThingModelFormula {
    private static final int MAX_LENGTH = 2000;
    private static final int MAX_DEPENDENCIES = 32;
    private static final int MAX_DEPTH = 64;
    private static final Set<String> UNARY_FUNCTIONS = Set.of(
            "square", "sqrt", "sin", "cos", "tan", "asin", "acos", "atan",
            "abs", "ln", "log10", "exp", "floor", "ceil", "round");
    private static final Set<String> BINARY_FUNCTIONS = Set.of("pow", "min", "max");

    public Formula parse(String expression) {
        String text = expression == null ? "" : expression.trim();
        if (text.isEmpty()) throw new BusinessException("请填写计算公式");
        if (text.length() > MAX_LENGTH) throw new BusinessException("计算公式不能超过2000个字符");
        Parser parser = new Parser(text);
        Node root = parser.expression(0);
        parser.skipWhitespace();
        if (!parser.end()) throw parser.error("存在无法识别的内容");
        if (parser.dependencies.size() > MAX_DEPENDENCIES) throw new BusinessException("一个公式最多引用32个物模型");
        return new Formula(text, root, java.util.Collections.unmodifiableSet(new LinkedHashSet<>(parser.dependencies)));
    }

    public BigDecimal evaluate(Formula formula, Map<String, BigDecimal> values) {
        double result = formula.root.evaluate(values == null ? Map.of() : values);
        if (!Double.isFinite(result)) throw new BusinessException("计算结果无效，请检查除零、开方或函数定义域");
        return BigDecimal.valueOf(result).stripTrailingZeros();
    }

    public BigDecimal evaluate(String expression, Map<String, BigDecimal> values) {
        return evaluate(parse(expression), values);
    }

    public static final class Formula {
        private final String expression;
        private final Node root;
        private final Set<String> dependencies;

        private Formula(String expression, Node root, Set<String> dependencies) {
            this.expression = expression;
            this.root = root;
            this.dependencies = dependencies;
        }

        public String expression() { return expression; }
        public Set<String> dependencies() { return dependencies; }
    }

    @FunctionalInterface
    private interface Node {
        double evaluate(Map<String, BigDecimal> values);
    }

    private static final class Parser {
        private final String text;
        private final Set<String> dependencies = new LinkedHashSet<>();
        private int position;

        private Parser(String text) { this.text = text; }

        private Node expression(int depth) { return additive(depth); }

        private Node additive(int depth) {
            Node left = multiplicative(depth);
            while (true) {
                skipWhitespace();
                if (take('+')) { Node right = multiplicative(depth); left = binary(left, right, '+'); }
                else if (take('-')) { Node right = multiplicative(depth); left = binary(left, right, '-'); }
                else return left;
            }
        }

        private Node multiplicative(int depth) {
            Node left = unary(depth);
            while (true) {
                skipWhitespace();
                if (take('*')) { Node right = unary(depth); left = binary(left, right, '*'); }
                else if (take('/')) { Node right = unary(depth); left = binary(left, right, '/'); }
                else if (take('%')) { Node right = unary(depth); left = binary(left, right, '%'); }
                else return left;
            }
        }

        private Node unary(int depth) {
            checkDepth(depth);
            skipWhitespace();
            if (take('+')) return unary(depth + 1);
            if (take('-')) {
                Node value = unary(depth + 1);
                return values -> -value.evaluate(values);
            }
            return power(depth);
        }

        private Node power(int depth) {
            Node left = primary(depth);
            skipWhitespace();
            if (!take('^')) return left;
            Node right = unary(depth + 1);
            return values -> Math.pow(left.evaluate(values), right.evaluate(values));
        }

        private Node primary(int depth) {
            checkDepth(depth);
            skipWhitespace();
            if (end()) throw error("公式不完整");
            char current = text.charAt(position);
            if (Character.isDigit(current) || current == '.') {
                throw error("不能直接输入数字或固定系数，请新建固定值物模型后引用");
            }
            if (take('(')) {
                Node value = expression(depth + 1);
                expect(')');
                return value;
            }
            if (!isIdentifierStart(current)) throw error("此处需要物模型引用、括号或函数");
            String identifier = identifier();
            skipWhitespace();
            if (take('(')) return function(identifier, depth);
            if (identifier.contains(".")) {
                for (String segment : identifier.split("\\.", -1)) validateSegment(segment);
            } else validateSegment(identifier);
            dependencies.add(identifier);
            return values -> {
                BigDecimal value = values.get(identifier);
                if (value == null) throw new BusinessException("缺少物模型「" + identifier + "」的值");
                return value.doubleValue();
            };
        }

        private Node function(String name, int depth) {
            List<Node> arguments = new ArrayList<>();
            skipWhitespace();
            if (!take(')')) {
                do { arguments.add(expression(depth + 1)); skipWhitespace(); } while (take(','));
                expect(')');
            }
            if ((UNARY_FUNCTIONS.contains(name) && arguments.size() != 1)
                    || (BINARY_FUNCTIONS.contains(name) && arguments.size() != 2)
                    || (!UNARY_FUNCTIONS.contains(name) && !BINARY_FUNCTIONS.contains(name))) {
                throw error("不支持的函数或参数个数：" + name);
            }
            Node first = arguments.get(0);
            Node second = arguments.size() == 2 ? arguments.get(1) : null;
            return values -> apply(name, first.evaluate(values), second == null ? 0 : second.evaluate(values));
        }

        private double apply(String name, double first, double second) {
            return switch (name) {
                case "square" -> first * first;
                case "sqrt" -> Math.sqrt(first);
                case "sin" -> Math.sin(first);
                case "cos" -> Math.cos(first);
                case "tan" -> Math.tan(first);
                case "asin" -> Math.asin(first);
                case "acos" -> Math.acos(first);
                case "atan" -> Math.atan(first);
                case "abs" -> Math.abs(first);
                case "ln" -> Math.log(first);
                case "log10" -> Math.log10(first);
                case "exp" -> Math.exp(first);
                case "floor" -> Math.floor(first);
                case "ceil" -> Math.ceil(first);
                case "round" -> Math.round(first);
                case "pow" -> Math.pow(first, second);
                case "min" -> Math.min(first, second);
                case "max" -> Math.max(first, second);
                default -> throw new BusinessException("不支持的函数：" + name);
            };
        }

        private Node binary(Node left, Node right, char operator) {
            return values -> {
                double a = left.evaluate(values);
                double b = right.evaluate(values);
                if ((operator == '/' || operator == '%') && b == 0) throw new BusinessException("除数不能为零");
                return switch (operator) {
                    case '+' -> a + b;
                    case '-' -> a - b;
                    case '*' -> a * b;
                    case '/' -> a / b;
                    case '%' -> a % b;
                    default -> throw new BusinessException("不支持的运算符");
                };
            };
        }

        private String identifier() {
            int start = position;
            while (!end()) {
                char current = text.charAt(position);
                if (isIdentifierStart(current) || Character.isDigit(current) || current == '_' || current == '.') position++;
                else break;
            }
            return text.substring(start, position);
        }

        private void validateSegment(String segment) {
            if (segment.isEmpty() || !segment.matches("[A-Za-z][A-Za-z0-9_]*")) throw error("物模型引用格式无效");
        }

        private void expect(char expected) {
            skipWhitespace();
            if (!take(expected)) throw error("缺少「" + expected + "」");
        }

        private boolean take(char expected) {
            skipWhitespace();
            if (end() || text.charAt(position) != expected) return false;
            position++;
            return true;
        }

        private void skipWhitespace() {
            while (!end() && Character.isWhitespace(text.charAt(position))) position++;
        }

        private boolean end() { return position >= text.length(); }
        private boolean isIdentifierStart(char value) { return Character.isLetter(value) && value < 128; }
        private void checkDepth(int depth) { if (depth > MAX_DEPTH) throw error("公式嵌套不能超过64层"); }
        private BusinessException error(String message) { return new BusinessException("公式第" + (position + 1) + "个字符附近：" + message); }
    }
}
