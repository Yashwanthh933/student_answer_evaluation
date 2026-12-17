package com.answerscripts.csv;

import java.util.ArrayList;
import java.util.List;

public final class CsvParser {

    private CsvParser() {}

    public static List<CsvRow> parse(String csv) {
        List<CsvRow> rows = new ArrayList<>();
        List<String> fields = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        boolean quoteClosed = false;
        int line = 1;
        int rowStartLine = 1;

        for (int i = 0; i < csv.length(); i++) {
            char current = csv.charAt(i);
            if (quoted) {
                if (current == '"') {
                    if (i + 1 < csv.length() && csv.charAt(i + 1) == '"') {
                        field.append('"');
                        i++;
                    } else {
                        quoted = false;
                        quoteClosed = true;
                    }
                } else {
                    field.append(current);
                    if (current == '\r') {
                        if (i + 1 < csv.length() && csv.charAt(i + 1) == '\n') {
                            field.append('\n');
                            i++;
                        }
                        line++;
                    } else if (current == '\n') {
                        line++;
                    }
                }
                continue;
            }

            if (quoteClosed && current != ',' && current != '\r' && current != '\n') {
                if (Character.isWhitespace(current)) continue;
                throw new IllegalArgumentException("Unexpected text after a quoted CSV value on line " + line + ".");
            }
            if (current == '"') {
                if (field.length() != 0 || quoteClosed) {
                    throw new IllegalArgumentException("Unexpected quote in CSV value on line " + line + ".");
                }
                quoted = true;
            } else if (current == ',') {
                fields.add(field.toString());
                field.setLength(0);
                quoteClosed = false;
            } else if (current == '\r' || current == '\n') {
                fields.add(field.toString());
                rows.add(new CsvRow(rowStartLine, List.copyOf(fields)));
                fields.clear();
                field.setLength(0);
                quoteClosed = false;
                if (current == '\r' && i + 1 < csv.length() && csv.charAt(i + 1) == '\n') i++;
                line++;
                rowStartLine = line;
            } else {
                field.append(current);
            }
        }

        if (quoted) throw new IllegalArgumentException("A quoted CSV value was not closed on line " + rowStartLine + ".");
        if (!fields.isEmpty() || field.length() > 0 || quoteClosed) {
            fields.add(field.toString());
            rows.add(new CsvRow(rowStartLine, List.copyOf(fields)));
        }
        return List.copyOf(rows);
    }

    public record CsvRow(int lineNumber, List<String> values) {}
}
