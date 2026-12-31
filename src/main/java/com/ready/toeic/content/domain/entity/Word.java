package com.ready.toeic.content.domain.entity;

import com.ready.toeic.content.domain.ContentStatus;
import com.ready.toeic.content.domain.PermissionStatus;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import java.util.ArrayList;
import java.util.List;

@Entity
public class Word {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String word;

    /** 없으면 등록한 순서로 낸다 */
    private Integer difficulty;

    private String provider;

    @Enumerated(EnumType.STRING)
    private PermissionStatus permissionStatus;

    @Enumerated(EnumType.STRING)
    private ContentStatus status;

    private Long importFileId;

    /** M1은 순번 1만 쓴다 (D02) */
    @OneToMany(mappedBy = "word", cascade = CascadeType.PERSIST)
    @OrderBy("seq")
    private List<WordMeaning> meanings = new ArrayList<>();

    protected Word() {
    }

    /** 협력 학원의 파일로 올린 단어. 허락받은 것만 올리고 바로 공개한다 (D-041, D-052) */
    public static Word imported(long importFileId, String name, Integer difficulty, String provider,
            String meaning, String example, String exampleMeaning) {
        Word word = new Word();
        word.importFileId = importFileId;
        word.word = name;
        word.difficulty = difficulty;
        word.provider = provider;
        word.permissionStatus = PermissionStatus.ALLOWED;
        word.status = ContentStatus.PUBLISHED;
        word.meanings.add(new WordMeaning(word, 1, meaning, example, exampleMeaning));
        return word;
    }
}
