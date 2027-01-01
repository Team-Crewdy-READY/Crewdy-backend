package com.ready.toeic.content.application.service;

import com.ready.toeic.global.error.ErrorBody;
import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;

/** 등록 파일을 줄로 나누고 틀린 줄을 모은다. 값은 글자로만 다루고 수식이나 HTML로 해석하지 않는다. */
final class CsvRows {

    static final int MAX_ROWS = 1000;
    /** MySQL TEXT의 상한 */
    private static final int TEXT_BYTES = 65_535;

    final List<Row> rows = new ArrayList<>();
    private final List<ErrorBody.Field> errors = new ArrayList<>();

    private CsvRows() {
    }

    static CsvRows read(byte[] file, Set<String> required, Set<String> optional) {
        CsvRows result = new CsvRows();
        try (CSVParser parser = CSVFormat.DEFAULT.builder().setIgnoreEmptyLines(false).get().parse(new StringReader(decode(file)))) {
            List<String> header = null;
            for (CSVRecord line : parser) {
                if (header == null) {
                    header = header(line, required, optional);
                } else if (!line.stream().allMatch(CsvRows::isBlank)) {
                    if (result.rows.size() == MAX_ROWS) {
                        throw InvalidImportException.file("한 파일에 1,000줄까지 올릴 수 있어요. 파일을 나눠 주세요.");
                    }
                    result.add(line, header);
                }
            }
        } catch (IOException | UncheckedIOException e) {
            throw InvalidImportException.file("CSV의 형식이 맞지 않아요. 큰따옴표를 확인해 주세요.");
        }
        if (result.rows.isEmpty()) {
            throw InvalidImportException.file("등록할 줄이 없어요.");
        }
        return result;
    }

    private static String decode(byte[] file) {
        try {
            String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(file)).toString();
            return text.startsWith("\uFEFF") ? text.substring(1) : text;   // 엑셀이 붙이는 BOM
        } catch (CharacterCodingException e) {
            throw InvalidImportException.file("UTF-8로 저장한 CSV 파일이 아니에요.");
        }
    }

    /** 제목 줄이 없으면 첫 문제가 제목 자리에 온다. 그래서 모르는 칸의 이름은 안내에 넣지 않는다 */
    private static List<String> header(CSVRecord line, Set<String> required, Set<String> optional) {
        List<String> names = line.stream().map(String::strip).toList();
        List<String> missing = required.stream().filter(name -> !names.contains(name)).sorted().toList();
        if (!missing.isEmpty()) {
            throw InvalidImportException.file("제목 줄에 빠진 칸이 있어요: " + String.join(", ", missing));
        }
        if (new HashSet<>(names).size() != names.size()
                || !names.stream().allMatch(name -> required.contains(name) || optional.contains(name))) {
            throw InvalidImportException.file("제목 줄에 모르는 칸이나 두 번 적은 칸이 있어요.");
        }
        return names;
    }

    private void add(CSVRecord line, List<String> header) {
        Row row = new Row((int) line.getRecordNumber());
        rows.add(row);
        if (line.size() != header.size()) {
            row.broken = true;
            row.error("file", "칸의 수가 제목 줄과 달라요.");
            return;
        }
        for (int i = 0; i < header.size(); i++) {
            row.values.put(header.get(i), isBlank(line.get(i)) ? "" : line.get(i).strip());
        }
    }

    /** 줄 바꿈 없는 공백이나 폭 없는 글자만 있어도 빈 칸이다 */
    static boolean isBlank(String value) {
        return value.matches("[\\s\\p{Z}\\p{Cc}\\p{Cf}]*");
    }

    /** DB는 값을 견줄 때 이런 보이지 않는 글자를 무시한다. 파일 안의 중복을 볼 때도 뺀다 */
    static String withoutInvisible(String value) {
        return value.replaceAll("[\\p{Cc}\\p{Cf}\\x{034F}\\x{FE00}-\\x{FE0F}]", "");
    }

    /** DB의 UNIQUE처럼 대소문자와 전각·반각, 보이지 않는 글자만 다른 값을 같은 것으로 본다. 단어는 대소문자를 구분하므로 쓰지 않는다 */
    static String key(String value) {
        return withoutInvisible(Normalizer.normalize(value, Normalizer.Form.NFKC)).toLowerCase(Locale.ROOT);
    }

    /** 틀린 줄이 하나라도 있으면 모두 알리고 멈춘다 */
    void throwIfInvalid() {
        if (!errors.isEmpty()) {
            throw new InvalidImportException(errors.stream().sorted(Comparator.comparing((ErrorBody.Field e) -> e.row().orElseThrow())).toList(), rows.size());
        }
    }

    final class Row {

        private final int number;
        private final Map<String, String> values = new HashMap<>();
        /** 칸이 밀려 있어 값을 볼 수 없다 */
        private boolean broken;

        private Row(int number) {
            this.number = number;
        }

        boolean isBroken() {
            return broken;
        }

        void error(String name, String message) {
            errors.add(new ErrorBody.Field(Optional.of(number), name, message));
        }

        /** 비었거나 칸이 없으면 null */
        String get(String name) {
            String value = values.get(name);
            return value == null || value.isEmpty() ? null : value;
        }

        /** 화면에서 똑같이 보이는 값을 한 가지로 맞춘다. 여러 가지 공백은 보통 공백 하나로 바꾼다 */
        void tidy(String name) {
            // 보이지 않는 글자를 먼저 빼야 그 앞뒤의 공백과 글자가 합쳐진다
            values.computeIfPresent(name, (key, value) -> Normalizer.normalize(
                    withoutInvisible(value.replaceAll("[\\s\\p{Z}]", " ")).replaceAll(" +", " "), Normalizer.Form.NFC).strip());
        }

        String require(String name) {
            String value = get(name);
            if (value == null) {
                error(name, "꼭 필요한 값이에요.");
            }
            return value;
        }

        String require(String name, int maxLength) {
            String value = require(name);
            if (value != null && value.codePointCount(0, value.length()) > maxLength) {
                error(name, maxLength + "자까지 쓸 수 있어요.");
            }
            return value;
        }

        String requireText(String name) {
            require(name);
            return text(name);
        }

        /** 길이를 정하지 않은 글 */
        String text(String name) {
            String value = get(name);
            if (value != null && value.getBytes(StandardCharsets.UTF_8).length > TEXT_BYTES) {
                error(name, "글이 너무 길어요.");
            }
            return value;
        }

        Integer level() {
            String value = get("level");
            if (value == null) {
                return null;
            }
            if (!value.matches("[1-5]")) {
                error("level", "난이도는 1~5 가운데 하나여야 해요.");
                return null;
            }
            return Integer.valueOf(value);
        }

        /** 허락받은 자료만 등록한다. 등록하면 바로 공개되기 때문이다 (D-041, D-052) */
        void requireAllowed() {
            String value = require("permission_status");
            if (value == null || value.equals("허용")) {
                return;
            }
            error("permission_status", Set.of("확인 전", "중지").contains(value) ? "사용 허락을 받은 자료만 등록할 수 있어요."
                    : "허락 상태는 확인 전, 허용, 중지 가운데 하나여야 해요.");
        }
    }
}
