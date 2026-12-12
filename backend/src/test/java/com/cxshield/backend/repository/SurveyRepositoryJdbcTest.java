package com.cxshield.backend.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import com.cxshield.backend.db.Db;
import com.cxshield.backend.entity.Branch;
import com.cxshield.backend.entity.Business;
import com.cxshield.backend.entity.Feedback;
import com.cxshield.backend.entity.QrCode;
import com.cxshield.backend.entity.ReviewPlatform;
import com.cxshield.backend.entity.SurveyResponse;
import com.cxshield.backend.entity.SurveySession;

/**
 * Các repository của luồng khảo sát truy vấn CSDL bằng SQL qua {@link Db} (JDBC) với vai trò service_role.
 */
class SurveyRepositoryJdbcTest {

    private static final Db.Session SERVICE = Db.Session.SERVICE;
    private static final UUID BUSINESS_ID = UUID.randomUUID();
    private static final UUID BRANCH_ID = UUID.randomUUID();
    private static final UUID QR_ID = UUID.randomUUID();
    private static final UUID SESSION_ID = UUID.randomUUID();
    private static final UUID RESPONSE_ID = UUID.randomUUID();
    private static final UUID FEEDBACK_ID = UUID.randomUUID();
    private static final UUID PLATFORM_ID = UUID.randomUUID();

    private Db db;
    private QrCodeRepository qrCodeRepository;
    private BranchRepository branchRepository;
    private BusinessRepository businessRepository;
    private SurveySessionRepository surveySessionRepository;
    private SurveyResponseRepository surveyResponseRepository;
    private FeedbackRepository feedbackRepository;
    private ReviewPlatformRepository reviewPlatformRepository;

    @BeforeEach
    void setUp() {
        db = mock(Db.class);
        when(db.service()).thenReturn(SERVICE);
        when(db.columns(any())).thenReturn(Map.of("id", UUID.randomUUID()));
        qrCodeRepository = new QrCodeRepository(db);
        branchRepository = new BranchRepository(db);
        businessRepository = new BusinessRepository(db);
        surveySessionRepository = new SurveySessionRepository(db);
        surveyResponseRepository = new SurveyResponseRepository(db);
        feedbackRepository = new FeedbackRepository(db);
        reviewPlatformRepository = new ReviewPlatformRepository(db);
    }

    @Test
    @DisplayName("QrCodeRepository: tìm mã QR theo code chỉ lấy mã đang ACTIVE")
    void qrCodeRepositoryFindByCode() {
        QrCode qrCode = new QrCode(QR_ID, BRANCH_ID, "MC-B04", "TABLE", "Bàn 04", "ACTIVE");
        when(db.one(eq(SERVICE), eq(QrCode.class), anyString(), any())).thenReturn(Optional.of(qrCode));

        Optional<QrCode> result = qrCodeRepository.findByCode(" MC-B04 ");

        assertThat(result).contains(qrCode);
        verify(db).one(eq(SERVICE), eq(QrCode.class), contains("from qr_codes where code = ? and status = 'ACTIVE'"),
                eq("MC-B04"));
    }

    @Test
    @DisplayName("QrCodeRepository: lưu mã QR bằng INSERT ... ON CONFLICT trên qr_codes")
    void qrCodeRepositorySave() {
        QrCode qrCode = new QrCode(QR_ID, BRANCH_ID, "MC-B04", "TABLE", "Bàn 04", "ACTIVE");

        qrCodeRepository.save(qrCode);

        verify(db).columns(qrCode);
        verify(db).upsert(eq(SERVICE), eq("qr_codes"), eq("id"), anyMap());
    }

    @Test
    @DisplayName("BranchRepository: tìm chi nhánh theo id")
    void branchRepositoryFindById() {
        Branch branch = new Branch(BRANCH_ID, BUSINESS_ID, "CN-Q1", "Chi nhánh Q1", "123 Lê Lợi", "0901234567", "ACTIVE");
        when(db.one(eq(SERVICE), eq(Branch.class), anyString(), any())).thenReturn(Optional.of(branch));

        assertThat(branchRepository.findById(BRANCH_ID)).contains(branch);
        verify(db).one(eq(SERVICE), eq(Branch.class), eq("select * from branches where id = ?"), eq(BRANCH_ID));
    }

    @Test
    @DisplayName("BusinessRepository: tìm cơ sở kinh doanh theo id")
    void businessRepositoryFindById() {
        Business business = new Business(BUSINESS_ID, "Maison Coffee", "Maison Coffee", "F&B", "0901234567", null,
                "#2C1810", null, "maison", "ACTIVE");
        when(db.one(eq(SERVICE), eq(Business.class), anyString(), any())).thenReturn(Optional.of(business));

        assertThat(businessRepository.findById(BUSINESS_ID)).contains(business);
        verify(db).one(eq(SERVICE), eq(Business.class), eq("select * from businesses where id = ?"), eq(BUSINESS_ID));
    }

    @Test
    @DisplayName("SurveySessionRepository: lưu phiên khảo sát vào survey_sessions")
    void surveySessionRepositorySave() {
        SurveySession session = new SurveySession();
        session.setId(SESSION_ID);
        session.setBusinessId(BUSINESS_ID);
        session.setBranchId(BRANCH_ID);
        session.setQrCodeId(QR_ID);
        session.setStatus("STARTED");

        surveySessionRepository.save(session);

        verify(db).columns(session);
        verify(db).upsert(eq(SERVICE), eq("survey_sessions"), eq("id"), anyMap());
    }

    @Test
    @DisplayName("SurveyResponseRepository: lưu kết quả đánh giá vào survey_responses")
    void surveyResponseRepositorySave() {
        SurveyResponse response = new SurveyResponse();
        response.setId(RESPONSE_ID);
        response.setBusinessId(BUSINESS_ID);
        response.setSessionId(SESSION_ID);
        response.setStarRating(5);
        response.setSentimentGroup("SATISFIED");

        surveyResponseRepository.save(response);

        verify(db).columns(response);
        verify(db).upsert(eq(SERVICE), eq("survey_responses"), eq("id"), anyMap());
    }

    @Test
    @DisplayName("FeedbackRepository: lưu góp ý vào feedbacks")
    void feedbackRepositorySave() {
        Feedback feedback = new Feedback();
        feedback.setId(FEEDBACK_ID);
        feedback.setBusinessId(BUSINESS_ID);
        feedback.setBranchId(BRANCH_ID);
        feedback.setResponseId(RESPONSE_ID);
        feedback.setCommentText("Không gian sạch sẽ");

        feedbackRepository.save(feedback);

        verify(db).columns(feedback);
        verify(db).upsert(eq(SERVICE), eq("feedbacks"), eq("id"), anyMap());
    }

    @Test
    @DisplayName("FeedbackRepository: tìm góp ý theo response_id")
    void feedbackRepositoryFindByResponseId() {
        Feedback feedback = new Feedback();
        feedback.setId(FEEDBACK_ID);
        feedback.setResponseId(RESPONSE_ID);
        when(db.one(eq(SERVICE), eq(Feedback.class), anyString(), any())).thenReturn(Optional.of(feedback));

        Optional<Feedback> result = feedbackRepository.findByResponseId(RESPONSE_ID);

        assertThat(result).isPresent();
        assertThat(result.get().getId()).isEqualTo(FEEDBACK_ID);
        verify(db).one(eq(SERVICE), eq(Feedback.class), contains("from feedbacks where response_id = ?"),
                eq(RESPONSE_ID));
    }

    @Test
    @DisplayName("ReviewPlatformRepository: tìm nền tảng đang bật của chi nhánh")
    void reviewPlatformRepositoryFindByBranchId() {
        ReviewPlatform platform = new ReviewPlatform(PLATFORM_ID, BRANCH_ID, "Google Maps", "ChIJ123",
                "https://maps.google.com", "Maison Q1", "123 Lê Lợi");
        when(db.one(eq(SERVICE), eq(ReviewPlatform.class), anyString(), any())).thenReturn(Optional.of(platform));

        Optional<ReviewPlatform> result = reviewPlatformRepository.findByBranchId(BRANCH_ID);

        assertThat(result).isPresent();
        assertThat(result.get().getPlatformName()).isEqualTo("Google Maps");
        verify(db).one(eq(SERVICE), eq(ReviewPlatform.class),
                contains("where branch_id = ? and is_active = true"), eq(BRANCH_ID));
    }

    @Test
    @DisplayName("Spring tạo các repository khảo sát bằng constructor có Db, không rơi về bộ nhớ trong")
    void springWiresDbIntoSurveyRepositories() throws Exception {
        try (AnnotationConfigApplicationContext ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean(Db.class, () -> db);
            ctx.register(QrCodeRepository.class, BranchRepository.class, BusinessRepository.class,
                    SurveySessionRepository.class, SurveyResponseRepository.class,
                    FeedbackRepository.class, ReviewPlatformRepository.class);
            ctx.refresh();

            for (Class<?> type : List.of(QrCodeRepository.class, BranchRepository.class, BusinessRepository.class,
                    SurveySessionRepository.class, SurveyResponseRepository.class,
                    FeedbackRepository.class, ReviewPlatformRepository.class)) {
                Field field = type.getDeclaredField("db");
                field.setAccessible(true);
                assertThat(field.get(ctx.getBean(type)))
                        .as(type.getSimpleName() + " phải dùng Db")
                        .isSameAs(db);
            }
        }
    }

    @Test
    @DisplayName("QrCodeRepository chạy với CSDL không chứa mã QR mẫu MC-B04")
    void databaseQrRepositoryHasNoSampleCode() {
        when(db.one(eq(SERVICE), eq(QrCode.class), anyString(), any())).thenReturn(Optional.empty());

        assertThat(qrCodeRepository.findByCode("MC-B04")).isEmpty();
        assertThat(qrCodeRepository.findAll()).isEmpty();
    }

}
