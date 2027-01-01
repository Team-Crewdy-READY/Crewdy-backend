package com.ready.toeic.content.application.service;

import com.ready.toeic.content.domain.entity.ImportFile;
import com.ready.toeic.content.domain.entity.ImportFileRepository;
import com.ready.toeic.global.logging.LogEvent;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.Optional;
import org.hibernate.exception.ConstraintViolationException;
import org.hibernate.exception.ConstraintViolationException.ConstraintKind;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/** 파일 하나를 한 트랜잭션으로 등록한다. 한 줄이라도 틀리면 0건이고, 같은 파일은 처음 결과를 준다 (D02). */
@Service
public class ImportService {

    private static final Logger log = LoggerFactory.getLogger(ImportService.class);
    private static final int MAX_FILE_NAME = 500;

    private final ImportFileRepository files;
    private final QuestionImporter questions;
    private final WordImporter words;
    private final LessonImporter lessons;
    private final TransactionTemplate transaction;
    private final Clock clock;

    ImportService(ImportFileRepository files, QuestionImporter questions, WordImporter words, LessonImporter lessons,
            TransactionTemplate transaction, Clock clock) {
        this.files = files;
        this.questions = questions;
        this.words = words;
        this.lessons = lessons;
        this.transaction = transaction;
        this.clock = clock;
    }

    public ImportResult importQuestions(String fileName, byte[] content, long accountId) {
        return importFile(questions, fileName, content, accountId);
    }

    public ImportResult importWords(String fileName, byte[] content, long accountId) {
        return importFile(words, fileName, content, accountId);
    }

    public ImportResult importLessons(String fileName, byte[] content, long accountId) {
        return importFile(lessons, fileName, content, accountId);
    }

    private ImportResult importFile(FileImporter importer, String fileName, byte[] content, long accountId) {
        String hash = sha256(content);
        try {
            return saveOrRetry(importer, fileName, content, hash, accountId);
        } catch (InvalidImportException e) {
            log.atInfo().addKeyValue("event", LogEvent.IMPORT_REJECTED).addKeyValue("rows", e.rowCount())
                    .addKeyValue("invalidRows", e.fields().stream().flatMap(f -> f.row().stream()).distinct().count()).log("등록 파일을 거절함");
            throw e;
        }
    }

    /** 같은 파일이나 같은 번호, 단어, 제목이 동시에 들어오면, 먼저 저장된 것이 보이는 새 트랜잭션에서 한 번 더 본다 */
    private ImportResult saveOrRetry(FileImporter importer, String fileName, byte[] content, String hash, long accountId) {
        try {
            return transaction.execute(status -> save(importer, fileName, content, hash, accountId));
        } catch (DataIntegrityViolationException | PessimisticLockingFailureException e) {
            return saveAgain(importer, fileName, content, hash, accountId);
        }
    }

    /** 다시 봐도 UNIQUE에 걸리면 DB만 같게 보는 값(あ와 ア, ①과 ❶)이 있는 것이라 파일이 틀렸다고 알린다 */
    private ImportResult saveAgain(FileImporter importer, String fileName, byte[] content, String hash, long accountId) {
        try {
            return transaction.execute(status -> save(importer, fileName, content, hash, accountId));
        } catch (DataIntegrityViolationException e) {
            if (e.getCause() instanceof ConstraintViolationException c && c.getKind() == ConstraintKind.UNIQUE) {
                throw InvalidImportException.file("이미 등록했거나 파일 안에서 겹치는 값이 있어요.");
            }
            throw e;
        }
    }

    private ImportResult save(FileImporter importer, String fileName, byte[] content, String hash, long accountId) {
        Optional<ImportFile> before = files.findByKindAndContentHash(importer.kind(), hash);
        if (before.isPresent()) {
            return ImportResult.of(before.get());
        }
        CsvRows csv = importer.read(content);
        ImportFile file = files.saveAndFlush(new ImportFile(importer.kind(), shorten(fileName), hash, csv.rows.size(), accountId,
                clock.instant().truncatedTo(ChronoUnit.MICROS)));
        importer.save(csv, file.getId());
        log.atInfo().addKeyValue("event", LogEvent.IMPORT_COMPLETED).addKeyValue("rows", file.getRowCount()).log("파일을 등록함");
        return ImportResult.of(file);
    }

    private static String shorten(String name) {
        return name.codePointCount(0, name.length()) <= MAX_FILE_NAME ? name : name.substring(0, name.offsetByCodePoints(0, MAX_FILE_NAME));
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
