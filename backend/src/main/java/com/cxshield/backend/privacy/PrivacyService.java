package com.cxshield.backend.privacy;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.privacy.PrivacyDtos.*;

@Service
public class PrivacyService {
    private static final Set<String> ROLES = Set.of("OWNER");
    private static final Set<String> TYPES = Set.of("CUSTOMER_PROFILE", "FEEDBACK", "SURVEY_SESSION", "SURVEY_RESPONSE", "SURVEY_ANSWER", "NPS_RESPONSE", "POS_TRANSACTION");
    private static final Set<String> ACTIONS = Set.of("ANONYMIZE", "DELETE");
    private static final Set<String> REQUEST_TYPES = Set.of("ACCESS", "RECTIFY", "ERASE", "RESTRICT", "EXPORT");
    private static final Set<String> STATUSES = Set.of("RECEIVED", "IN_PROGRESS", "COMPLETED", "REJECTED");
    private static final Set<String> CHANNELS = Set.of("STAFF", "PHONE", "EMAIL", "WEB");

    private final AccountRepository accounts;
    private final PrivacyRepository repository;
    public PrivacyService(AccountRepository accounts, PrivacyRepository repository) { this.accounts=accounts; this.repository=repository; }

    public Settings settings(String token, UUID user, UUID business) { requireOwner(token,user,business); return repository.settings(business); }
    public Settings saveSettings(String token, UUID user, UUID business, Settings value) {
        requireOwner(token,user,business);
        if (value.policyUrl()!=null && !value.policyUrl().isBlank() && !value.policyUrl().matches("https://[^\\s]+")) throw ApiException.badRequest("INVALID_POLICY_URL","Đường dẫn chính sách phải bắt đầu bằng https://.");
        repository.saveSettings(business,value); return value;
    }
    public List<Policy> policies(String token, UUID user, UUID business) { requireOwner(token,user,business); return repository.policies(business); }
    public Policy savePolicy(String token, UUID user, UUID business, UpsertPolicy p) {
        requireOwner(token,user,business);
        if (p==null || !TYPES.contains(p.dataType()) || !ACTIONS.contains(p.action()) || p.afterDays()<30 || p.afterDays()>3650) throw ApiException.badRequest("INVALID_RETENTION_POLICY","Chọn loại dữ liệu, hành động hợp lệ và thời hạn từ 30 đến 3650 ngày.");
        return repository.savePolicy(business,p);
    }
    public List<SubjectRequest> requests(String token, UUID user, UUID business) { requireOwner(token,user,business); return repository.requests(business); }
    public List<CustomerOption> customers(String token,UUID user,UUID business){requireOwner(token,user,business);return repository.customers(business);}
    public SubjectRequest createRequest(String token, UUID user, UUID business, CreateRequest p) {
        requireOwner(token,user,business);
        if(p==null || !REQUEST_TYPES.contains(p.type())) throw ApiException.badRequest("INVALID_REQUEST_TYPE","Loại yêu cầu dữ liệu không hợp lệ.");
        if(p.customerId()==null || !repository.ownsCustomer(business,p.customerId())) throw ApiException.badRequest("CUSTOMER_NOT_FOUND","Chọn khách hàng thuộc doanh nghiệp này trước khi tạo yêu cầu.");
        String channel=p.channel()==null?"STAFF":p.channel().trim().toUpperCase(java.util.Locale.ROOT);
        if(!CHANNELS.contains(channel)) throw ApiException.badRequest("INVALID_REQUEST_CHANNEL","Kênh tiếp nhận yêu cầu không hợp lệ.");
        return repository.createRequest(business,p.customerId(),p.type(),channel);
    }
    public SubjectRequest updateRequest(String token, UUID user, UUID business, UUID id, UpdateRequestStatus p) {
        requireOwner(token,user,business);
        if(p==null || !STATUSES.contains(p.status())) throw ApiException.badRequest("INVALID_REQUEST_STATUS","Trạng thái yêu cầu không hợp lệ.");
        if(p.resultFileUrl()!=null && !p.resultFileUrl().isBlank() && !p.resultFileUrl().matches("https://[^\\s]+")) throw ApiException.badRequest("INVALID_RESULT_URL","Đường dẫn tệp kết quả phải bắt đầu bằng https://.");
        return repository.updateRequest(business,id,p.status(),p.resultFileUrl()).orElseThrow(()->ApiException.notFound("REQUEST_NOT_FOUND","Không tìm thấy yêu cầu dữ liệu."));
    }
    public RunPreview preview(String token, UUID user, UUID business) {
        requireOwner(token,user,business);
        Settings settings=repository.settings(business);
        List<Policy> enabled=repository.policies(business).stream().filter(Policy::enabled).toList();
        int count=enabled.stream().mapToInt(p->repository.countEligible(business,p.dataType(),p.afterDays())).sum();
        return new RunPreview(settings.autoRetentionEnabled(),count,enabled.stream().map(Policy::dataType).distinct().toList(),
                settings.autoRetentionEnabled()?"Chế độ tự động đang bật. Các định danh sẽ được loại bỏ theo chính sách đã bật, còn số liệu tổng hợp được giữ lại.":"Chế độ xem trước: chưa thay đổi, ẩn danh hóa hoặc xóa dữ liệu nào. Hãy bật tác vụ tự động sau khi rà soát chính sách.");
    }
    private void requireOwner(String token, UUID user, UUID business) {
        boolean owner=accounts.findActiveMemberships(token,user).stream().anyMatch(m->business.equals(m.businessId()) && m.roles()!=null && "OWNER".equalsIgnoreCase(m.roles().name()));
        if(!owner) throw new ApiException(HttpStatus.FORBIDDEN,"PRIVACY_OWNER_ONLY","Chỉ chủ doanh nghiệp mới được quản lý quyền riêng tư và lưu trữ dữ liệu.");
    }
}
