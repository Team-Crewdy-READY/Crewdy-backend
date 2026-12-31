package com.ready.toeic.content.application.service;

import com.ready.toeic.content.domain.ChoiceTrap;
import com.ready.toeic.content.domain.ImportKind;
import com.ready.toeic.content.domain.entity.Question;
import com.ready.toeic.content.domain.entity.QuestionRepository;
import com.ready.toeic.content.domain.entity.QuestionType;
import com.ready.toeic.content.domain.entity.QuestionTypeRepository;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** 문제 파일의 칸을 검사하고 저장한다. 칸의 뜻은 기획안 6장의 표와 같다. */
@Component
class QuestionImporter implements FileImporter {

    /** 문제 파일은 Part 5만 받는다. 나머지는 묶음으로 받는다 (D-102) */
    private static final int PART = 5;
    private static final int DEFAULT_LEVEL = 3;
    private static final List<String> LABELS = List.of("A", "B", "C", "D");
    private static final Set<String> TRAPS = Arrays.stream(ChoiceTrap.values()).map(Enum::name).collect(Collectors.toSet());

    private static final Set<String> REQUIRED = Set.of("code", "part", "type", "sentence", "choice_a", "choice_b", "choice_c", "choice_d",
            "answer", "explanation", "reason_a", "reason_b", "reason_c", "reason_d", "provider", "permission_status");
    private static final Set<String> OPTIONAL = Set.of("group_code", "translation", "level", "trap_a", "trap_b", "trap_c", "trap_d");

    private final QuestionRepository questions;
    private final QuestionTypeRepository types;

    QuestionImporter(QuestionRepository questions, QuestionTypeRepository types) {
        this.questions = questions;
        this.types = types;
    }

    @Override
    public ImportKind kind() {
        return ImportKind.QUESTION;
    }

    @Override
    public CsvRows read(byte[] content) {
        CsvRows csv = CsvRows.read(content, REQUIRED, OPTIONAL);
        Set<String> typeNames = typeIds().keySet();
        Set<String> seen = new HashSet<>();
        for (CsvRows.Row row : csv.rows) {
            if (!row.isBroken()) {
                check(row, typeNames, seen);
            }
        }
        checkExisting(csv);
        csv.throwIfInvalid();
        return csv;
    }

    @Override
    public void save(CsvRows csv, long importFileId) {
        Map<String, Long> typeIds = typeIds();
        List<Question> saved = new ArrayList<>();
        for (CsvRows.Row row : csv.rows) {
            Integer level = row.level();
            Question question = Question.imported(importFileId, row.get("code"), PART, typeIds.get(row.get("type")), row.get("sentence"),
                    row.get("answer"), row.get("explanation"), row.get("translation"), level == null ? DEFAULT_LEVEL : level, row.get("provider"));
            for (String label : LABELS) {
                String trap = row.get(column("trap", label));
                question.addChoice(label, row.get(column("choice", label)), row.get(column("reason", label)),
                        trap == null ? ChoiceTrap.UNKNOWN : ChoiceTrap.valueOf(trap));
            }
            saved.add(question);
        }
        questions.saveAllAndFlush(saved);
    }

    private static void check(CsvRows.Row row, Set<String> typeNames, Set<String> seen) {
        String code = row.require("code", 50);
        if (code != null && !seen.add(key(code))) {
            row.error("code", "파일 안에 같은 문제 번호가 있어요.");
        }
        String part = row.require("part");
        if (part != null && !part.equals(String.valueOf(PART))) {
            row.error("part", "문제 파일은 Part 5만 등록할 수 있어요.");
        }
        if (row.get("group_code") != null) {
            row.error("group_code", "Part 5는 묶음 번호를 비워 주세요.");
        }
        String type = row.require("type");
        if (type != null && !typeNames.contains(type)) {
            row.error("type", "유형 목록에 없는 이름이에요.");
        }
        row.requireText("sentence");
        row.requireText("explanation");
        row.text("translation");
        row.level();
        row.require("provider", 100);
        row.requireAllowed();

        String answer = row.require("answer");
        if (answer != null && !LABELS.contains(answer)) {
            row.error("answer", "정답은 A~D 가운데 하나여야 해요.");
            answer = null;
        }
        for (String label : LABELS) {
            row.require(column("choice", label), 500);
            checkReason(row, label, answer);
        }
    }

    /** 정답 보기만 이유를 비운다. 정답을 모르면 무엇이 비어야 하는지 알 수 없어 보지 않는다 */
    private static void checkReason(CsvRows.Row row, String label, String answer) {
        String reason = column("reason", label);
        String trap = column("trap", label);
        boolean correct = label.equals(answer);
        if (correct && row.get(reason) != null) {
            row.error(reason, "정답 보기의 이유는 비워 주세요.");
        } else if (answer != null && !correct) {
            row.requireText(reason);
        }
        if (row.get(trap) != null && !TRAPS.contains(row.get(trap))) {
            row.error(trap, "보기를 고르는 이유의 목록에 없는 값이에요.");
        } else if (correct && row.get(trap) != null) {
            row.error(trap, "정답 보기에는 고르는 이유를 적지 않아요.");
        }
    }

    /** 덮어쓰지 않는다. 고칠 때는 숨기고 새 번호로 올린다 (D02) */
    private void checkExisting(CsvRows csv) {
        Set<String> codes = csv.rows.stream().map(row -> row.get("code")).filter(Objects::nonNull).collect(Collectors.toSet());
        if (codes.isEmpty()) {
            return;
        }
        Set<String> existing = questions.findExistingNos(codes).stream().map(QuestionImporter::key).collect(Collectors.toSet());
        for (CsvRows.Row row : csv.rows) {
            if (row.get("code") != null && existing.contains(key(row.get("code")))) {
                row.error("code", "이미 등록한 문제 번호예요.");
            }
        }
    }

    /** DB의 UNIQUE처럼 대소문자와 전각·반각, 보이지 않는 글자만 다른 번호를 같은 것으로 본다 */
    private static String key(String code) {
        return CsvRows.withoutInvisible(Normalizer.normalize(code, Normalizer.Form.NFKC)).toLowerCase(Locale.ROOT);
    }

    private Map<String, Long> typeIds() {
        return types.findByPart(PART).stream().collect(Collectors.toMap(QuestionType::getName, QuestionType::getId));
    }

    private static String column(String prefix, String label) {
        return prefix + "_" + label.toLowerCase(Locale.ROOT);
    }
}
