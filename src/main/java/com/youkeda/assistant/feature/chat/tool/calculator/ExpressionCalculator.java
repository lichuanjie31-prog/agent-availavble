package com.youkeda.assistant.feature.chat.tool.calculator;

import java.util.Locale;

/** 只支持白名单数学语法的递归下降解析器，不执行任何脚本或 Java 代码。 */
final class ExpressionCalculator {
    private static final int MAX_EXPRESSION_LENGTH = 500;
    private static final int MAX_DEPTH = 64;

    double evaluate(String expression) {
        if (expression == null || expression.isBlank()) throw new CalculationException("EMPTY_EXPRESSION", "表达式不能为空");
        if (expression.length() > MAX_EXPRESSION_LENGTH) throw new CalculationException("EXPRESSION_TOO_LONG", "表达式最多500个字符");
        Parser parser = new Parser(expression.toLowerCase(Locale.ROOT));
        double value = parser.parseExpression();
        parser.skipSpaces();
        if (!parser.atEnd()) throw parser.error("无法识别的内容: " + parser.remaining());
        if (!Double.isFinite(value)) throw new CalculationException("NON_FINITE_RESULT", "计算结果不是有限数值");
        return value;
    }

    private static final class Parser {
        private final String input;
        private int pos;
        private int depth;

        private Parser(String input) { this.input = input; }

        private double parseExpression() {
            double value = parseTerm();
            while (true) {
                if (consume('+')) value += parseTerm();
                else if (consume('-')) value -= parseTerm();
                else return finite(value);
            }
        }

        private double parseTerm() {
            double value = parsePower();
            while (true) {
                if (consume('*')) value *= parsePower();
                else if (consume('/')) {
                    double divisor = parsePower();
                    if (divisor == 0d) throw new CalculationException("DIVISION_BY_ZERO", "除数不能为0");
                    value /= divisor;
                } else if (consume('%')) {
                    double divisor = parsePower();
                    if (divisor == 0d) throw new CalculationException("DIVISION_BY_ZERO", "取模的除数不能为0");
                    value %= divisor;
                } else return finite(value);
            }
        }

        private double parsePower() {
            double base = parseUnary();
            if (consume('^')) {
                double exponent = parsePower();
                if (Math.abs(exponent) > 10_000) throw new CalculationException("EXPONENT_TOO_LARGE", "指数绝对值不能超过10000");
                return finite(Math.pow(base, exponent));
            }
            return base;
        }

        private double parseUnary() {
            if (consume('+')) return parseUnary();
            if (consume('-')) return -parseUnary();
            return parsePrimary();
        }

        private double parsePrimary() {
            skipSpaces();
            if (consume('(')) {
                if (++depth > MAX_DEPTH) throw new CalculationException("TOO_DEEP", "括号嵌套不能超过64层");
                double value = parseExpression();
                require(')');
                depth--;
                return value;
            }
            if (peekLetter()) {
                String name = parseIdentifier();
                if (name.equals("pi")) return Math.PI;
                if (name.equals("e")) return Math.E;
                require('(');
                double argument = parseExpression();
                require(')');
                return applyFunction(name, argument);
            }
            return parseNumber();
        }

        private double applyFunction(String name, double value) {
            return finite(switch (name) {
                case "sqrt" -> {
                    if (value < 0) throw new CalculationException("DOMAIN_ERROR", "负数不能计算实数平方根");
                    yield Math.sqrt(value);
                }
                case "abs" -> Math.abs(value);
                case "sin" -> Math.sin(value);
                case "cos" -> Math.cos(value);
                case "tan" -> Math.tan(value);
                case "ln" -> {
                    if (value <= 0) throw new CalculationException("DOMAIN_ERROR", "ln参数必须大于0");
                    yield Math.log(value);
                }
                case "log", "log10" -> {
                    if (value <= 0) throw new CalculationException("DOMAIN_ERROR", "log参数必须大于0");
                    yield Math.log10(value);
                }
                case "floor" -> Math.floor(value);
                case "ceil" -> Math.ceil(value);
                case "round" -> Math.rint(value);
                default -> throw new CalculationException("UNKNOWN_FUNCTION", "不支持的函数: " + name);
            });
        }

        private double parseNumber() {
            skipSpaces();
            int start = pos;
            boolean dot = false;
            while (pos < input.length()) {
                char c = input.charAt(pos);
                if (Character.isDigit(c)) pos++;
                else if (c == '.' && !dot) { dot = true; pos++; }
                else break;
            }
            if (start == pos) throw error("此处需要数字");
            try { return Double.parseDouble(input.substring(start, pos)); }
            catch (NumberFormatException e) { throw error("数字格式错误"); }
        }

        private String parseIdentifier() {
            int start = pos;
            while (pos < input.length() && Character.isLetter(input.charAt(pos))) pos++;
            return input.substring(start, pos);
        }

        private boolean consume(char expected) {
            skipSpaces();
            if (pos < input.length() && input.charAt(pos) == expected) { pos++; return true; }
            return false;
        }

        private void require(char expected) {
            if (!consume(expected)) throw error("缺少 '" + expected + "'");
        }

        private boolean peekLetter() { skipSpaces(); return pos < input.length() && Character.isLetter(input.charAt(pos)); }
        private void skipSpaces() { while (pos < input.length() && Character.isWhitespace(input.charAt(pos))) pos++; }
        private boolean atEnd() { return pos >= input.length(); }
        private String remaining() { return input.substring(pos, Math.min(input.length(), pos + 30)); }
        private CalculationException error(String message) { return new CalculationException("INVALID_EXPRESSION", message + "（位置" + pos + "）"); }
        private double finite(double value) {
            if (!Double.isFinite(value)) throw new CalculationException("NON_FINITE_RESULT", "计算结果溢出或不是有限数值");
            return value;
        }
    }
}
