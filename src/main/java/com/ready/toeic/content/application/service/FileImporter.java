package com.ready.toeic.content.application.service;

import com.ready.toeic.content.domain.ImportKind;

/** 자료 종류마다 다른 것: 칸을 검사하고 저장하는 일 */
interface FileImporter {

    ImportKind kind();

    /** 틀린 줄이 하나라도 있으면 모두 모아 {@link InvalidImportException}을 던진다 */
    CsvRows read(byte[] content);

    void save(CsvRows csv, long importFileId);
}
