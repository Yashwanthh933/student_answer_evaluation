package com.answerscripts.exam;

public enum ExamType {
    MID_TERM_1("Mid Term 1"),
    MID_TERM_2("Mid Term 2"),
    END_SEMESTER("End Semester"),
    LEGACY(null);

    private final String displayName;

    ExamType(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }
}
