package com.ready.toeic.learning.practice.infrastructure.persistence;

import com.ready.toeic.learning.practice.domain.PilotLearnerHistory;
import com.ready.toeic.learning.practice.domain.PilotLearnerHistory.Activity;
import com.ready.toeic.learning.practice.domain.PilotLearnerHistory.PickedReview;
import com.ready.toeic.learning.practice.domain.PilotLearnerRecord.Kind;
import com.ready.toeic.learning.practice.domain.repository.PilotHistoryRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** practice의 표만 읽는다. 문제의 파트와 숨김은 content의 표에 있어 문제 번호만 준다 (코드컨벤션_BE 1장). */
@Repository
class JdbcPilotHistoryRepository implements PilotHistoryRepository {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    /** 첫날부터 20일 뒤가 3주차의 마지막 날이다. 네 지표 가운데 가장 멀리 본다 */
    private static final int LONGEST_DAYS = 20;

    private final JdbcClient jdbc;

    JdbcPilotHistoryRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** 여러 번 나눠 읽는 사이에 탈퇴하거나 답을 내도 한 시점의 기록을 본다. */
    @Override
    @Transactional(readOnly = true)
    public List<PilotLearnerHistory> findForWeek(LocalDate weekStart, Set<Long> excludedAccountIds) {
        LocalDate firstDay = weekStart.minusDays(LONGEST_DAYS);
        LocalDate nextWeek = weekStart.plusDays(7);
        LocalDateTime from = utc(firstDay);
        LocalDateTime until = utc(nextWeek);

        Map<Long, Learner> learners = new HashMap<>();
        for (long id : candidates(firstDay, nextWeek, from, until)) {
            if (!excludedAccountIds.contains(id)) {
                learners.put(id, new Learner());
            }
        }
        if (learners.isEmpty()) {
            return List.of();
        }
        // shortcut: 번호를 IN에 모두 적는다. 한 주에 셀 사람이 수천 명을 넘으면 나눠 읽는다
        Set<Long> ids = learners.keySet();
        jdbc.sql("SELECT account_id, MIN(study_date) AS first_day FROM study_set WHERE account_id IN (:ids) GROUP BY account_id")
                .param("ids", ids)
                .query((row, n) -> learners.get(row.getLong("account_id")).firstSetDay = row.getObject("first_day", LocalDate.class))
                .list();
        // 첫 답은 오래전이라도 함께 읽는다. 빼면 그다음 답을 첫 답으로 잘못 본다
        jdbc.sql("""
                SELECT a.account_id, a.answered_at, a.question_id
                FROM answer a
                JOIN (SELECT account_id, MIN(answered_at) AS first_at FROM answer
                      WHERE account_id IN (:ids) GROUP BY account_id) f ON f.account_id = a.account_id
                WHERE a.answered_at < :until AND (a.answered_at >= :from OR a.answered_at = f.first_at)
                """)
                .param("ids", ids).param("from", from).param("until", until)
                .query((row, n) -> add(learners, row, Kind.FIRST_ANSWER, row.getLong("question_id")))
                .list();
        jdbc.sql("""
                SELECT r.account_id, ra.answered_at
                FROM review_answer ra JOIN review r ON r.id = ra.review_id
                WHERE r.account_id IN (:ids) AND ra.answered_at >= :from AND ra.answered_at < :until
                """)
                .param("ids", ids).param("from", from).param("until", until)
                .query((row, n) -> add(learners, row, Kind.REVIEW, null))
                .list();
        jdbc.sql("""
                SELECT s.account_id, i.answered_at
                FROM word_item i JOIN word_set s ON s.id = i.word_set_id
                WHERE s.account_id IN (:ids) AND i.answered_at >= :from AND i.answered_at < :until
                """)
                .param("ids", ids).param("from", from).param("until", until)
                .query((row, n) -> add(learners, row, Kind.WORD, null))
                .list();
        // 고른 그날(한국 시각 00:00부터 24시간) 낸 답만 잇는다. DB의 시각은 UTC라 9시간을 뺀다
        jdbc.sql("""
                SELECT t.account_id, t.study_date, t.question_id, MIN(ra.answered_at) AS answered_at
                FROM today_review t
                LEFT JOIN review_answer ra ON ra.review_id = t.review_id
                     AND ra.answered_at >= TIMESTAMP(t.study_date) - INTERVAL 9 HOUR
                     AND ra.answered_at < TIMESTAMP(t.study_date) + INTERVAL 15 HOUR
                WHERE t.account_id IN (:ids) AND t.study_date >= :weekStart AND t.study_date < :nextWeek
                GROUP BY t.id, t.account_id, t.study_date, t.question_id
                """)
                .param("ids", ids).param("weekStart", weekStart).param("nextWeek", nextWeek)
                .query((row, n) -> learners.get(row.getLong("account_id")).pickedReviews.add(new PickedReview(
                        row.getObject("study_date", LocalDate.class), row.getLong("question_id"), instant(row))))
                .list();
        return learners.values().stream()
                .map(l -> new PilotLearnerHistory(l.firstSetDay, l.activities, l.pickedReviews))
                .toList();
    }

    /** 첫 답이나 첫 세트가 볼 기간에 있거나, 그 주에 오늘 복습을 고른 계정 */
    private List<Long> candidates(LocalDate firstDay, LocalDate nextWeek, LocalDateTime from, LocalDateTime until) {
        return jdbc.sql("""
                SELECT account_id FROM answer GROUP BY account_id
                HAVING MIN(answered_at) >= :from AND MIN(answered_at) < :until
                UNION
                SELECT account_id FROM study_set GROUP BY account_id
                HAVING MIN(study_date) >= :firstDay AND MIN(study_date) < :nextWeek
                UNION
                SELECT account_id FROM today_review WHERE study_date >= :weekStart AND study_date < :nextWeek
                """)
                .param("from", from).param("until", until)
                .param("firstDay", firstDay).param("weekStart", nextWeek.minusDays(7)).param("nextWeek", nextWeek)
                .query(Long.class).list();
    }

    private static boolean add(Map<Long, Learner> learners, ResultSet row, Kind kind, Long questionId) throws SQLException {
        return learners.get(row.getLong("account_id")).activities.add(new Activity(kind, instant(row), questionId));
    }

    /** DB의 시각은 UTC다. JVM의 시간대를 거치지 않게 적힌 그대로 읽는다. */
    private static Instant instant(ResultSet row) throws SQLException {
        LocalDateTime at = row.getObject("answered_at", LocalDateTime.class);
        return at == null ? null : at.toInstant(ZoneOffset.UTC);
    }

    private static LocalDateTime utc(LocalDate day) {
        return LocalDateTime.ofInstant(day.atStartOfDay(SEOUL).toInstant(), ZoneOffset.UTC);
    }

    /** 읽는 동안만 쓴다. 계정 번호는 이 클래스 밖으로 나가지 않는다. */
    private static final class Learner {
        private LocalDate firstSetDay;
        private final List<Activity> activities = new ArrayList<>();
        private final List<PickedReview> pickedReviews = new ArrayList<>();
    }
}
