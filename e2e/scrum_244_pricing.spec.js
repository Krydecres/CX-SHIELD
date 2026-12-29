const { test, expect } = require('@playwright/test');

const API_URL = process.env.API_URL || 'http://localhost:8080';
const EMAIL = process.env.TEST_EMAIL;
const PASS = process.env.TEST_PASS;

async function login(request) {
  const response = await request.post(`${API_URL}/api/v1/public/auth/login`, {
    data: { email: EMAIL, password: PASS },
  });
  if (response.status() !== 200) return null;
  return (await response.json()).accessToken;
}

test.describe('SCRUM-244: Pricing and plan selection API', () => {
  test('TC-244-A01: API trả về danh sách gói dịch vụ khi chưa đăng nhập bị 401', async ({ request }) => {
    const response = await request.get(`${API_URL}/api/v1/plans`);

    console.log(`[SCRUM-244] GET /api/v1/plans: ${response.status()}`);

    expect(response.status()).toBe(401);
  });

  test('TC-244-A02: API trả về danh sách gói dịch vụ với tài khoản OWNER', async ({ request }) => {
    if (!EMAIL || !PASS) {
      test.skip(true, 'Cần TEST_EMAIL/TEST_PASS để đăng nhập OWNER');
      return;
    }

    const token = await login(request);
    if (!token) {
      test.skip(true, 'Đăng nhập OWNER thất bại');
      return;
    }

    const response = await request.get(`${API_URL}/api/v1/plans`, {
      headers: { Authorization: `Bearer ${token}` },
    });

    console.log(`[SCRUM-244] GET /api/v1/plans (auth): ${response.status()}`);

    expect(response.status()).toBe(200);

    const body = await response.json();
    expect(body).toBeTruthy();

    // Hỗ trợ response dạng array trực tiếp hoặc { data: [...] }.
    const plans = Array.isArray(body) ? body : body.data;

    expect(Array.isArray(plans)).toBe(true);
    expect(plans.length).toBeGreaterThanOrEqual(3);

    const serialized = JSON.stringify(plans).toLowerCase();

    // Kiểm tra dữ liệu có đủ ba nhóm gói dịch vụ (tên gói hiển thị tiếng Việt).
    expect(serialized).toContain('cơ bản');
    expect(serialized).toContain('nâng cao');
    expect(serialized).toContain('chuỗi');
  });
});
