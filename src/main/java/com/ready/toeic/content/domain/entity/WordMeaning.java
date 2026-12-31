package com.ready.toeic.content.domain.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;

/** 단어의 뜻 하나와 그 예문 */
@Entity
public class WordMeaning {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    private Word word;

    private int seq;
    private String meaning;
    private String example;
    private String exampleMeaning;

    protected WordMeaning() {
    }

    WordMeaning(Word word, int seq, String meaning, String example, String exampleMeaning) {
        this.word = word;
        this.seq = seq;
        this.meaning = meaning;
        this.example = example;
        this.exampleMeaning = exampleMeaning;
    }
}
