package evcharger.auth;

import com.jayway.jsonpath.JsonPath;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthServiceIntegrationTest {
    private static final String SUPER_ADMIN_EMAIL = "root@evcharger.test";
    private static final String SUPER_ADMIN_PASSWORD = "RootPassw0rd!";

    @Autowired
    MockMvc mvc;

    String superAdminToken;
    String platformId;
    String platformToken;

    /** Logs in as the application super user, then onboards a fresh platform (OEM) and its admin for this test. */
    @BeforeEach
    void loginSuperAdminAndOnboardPlatform() throws Exception {
        superAdminToken = login(SUPER_ADMIN_EMAIL, SUPER_ADMIN_PASSWORD, null);
        String platformAdminEmail = uniqueId("platadmin") + "@oem.test";
        String platformBody = json(post("/api/v1/platforms").header("Authorization", bearer(superAdminToken)),
                """
                {"platformCode":"%s","legalName":"Acme OEM Pvt Ltd","displayName":"Acme OEM",
                 "admin":{"fullName":"Pat Platform","email":"%s","password":"PatPassw0rd"}}"""
                        .formatted(uniqueId("OEM").toUpperCase(), platformAdminEmail))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        platformId = JsonPath.read(platformBody, "$.payload.platform.id");
        platformToken = login(platformAdminEmail, "PatPassw0rd", null);
    }

    @Test
    void envelopesSuccessValidationSecurityAndNotFoundResponses() throws Exception {
        mvc.perform(get("/api/v1/organizations").header("Authorization", bearer(superAdminToken))
                        .param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responseStatus.statusCode").value("200"))
                .andExpect(jsonPath("$.responseStatus.statusDesc").value("Success"))
                .andExpect(jsonPath("$.responseStatus.statusDetails.length()").value(0));
        String page = mvc.perform(get("/api/v1/organizations").header("Authorization", bearer(superAdminToken))
                        .param("size", "1"))
                .andReturn().getResponse().getContentAsString();
        int total = JsonPath.read(page, "$.payload.totalCount");
        assertThat(total).isGreaterThanOrEqualTo(0);
        mvc.perform(get("/api/v1/organizations").header("Authorization", bearer(superAdminToken))
                        .param("size", "1").param("page", "100000"))
                .andExpect(jsonPath("$.payload.organization.length()").value(0))
                .andExpect(jsonPath("$.payload.totalCount").value(total));

        json(post("/api/v1/auth/login"), "{\"password\":\"test\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.payload").doesNotExist())
                .andExpect(jsonPath("$.responseStatus.statusCode").value("400"))
                .andExpect(jsonPath("$.responseStatus.statusDesc").value("Bad request"))
                .andExpect(jsonPath("$.responseStatus.statusDetails[0].field").value("identifier"))
                .andExpect(jsonPath("$.responseStatus.statusDetails[0].message").isNotEmpty());
        json(post("/api/v1/auth/login"), "{")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.responseStatus.statusDetails[0].code").value("MALFORMED_REQUEST"));
        mvc.perform(get("/api/v1/organizations/" + UUID.randomUUID())
                        .header("Authorization", bearer(superAdminToken)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.payload").doesNotExist())
                .andExpect(jsonPath("$.responseStatus.statusCode").value("404"))
                .andExpect(jsonPath("$.responseStatus.statusDesc").value("Not found"))
                .andExpect(jsonPath("$.responseStatus.statusDetails[0].message").isNotEmpty());
        mvc.perform(get("/api/v1/organizations/not-a-uuid").header("Authorization", bearer(superAdminToken)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.responseStatus.statusDetails[0].field").value("orgId"));
        mvc.perform(get("/api/v1/no-such-endpoint").header("Authorization", bearer(superAdminToken)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.responseStatus.statusCode").value("404"));
        mvc.perform(delete("/api/v1/organizations").header("Authorization", bearer(superAdminToken)))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.responseStatus.statusCode").value("405"));
        mvc.perform(get("/api/v1/organizations"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.responseStatus.statusCode").value("401"));
        mvc.perform(get("/api/v1/organizations").header("Authorization", bearer("invalid")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.responseStatus.statusCode").value("401"));
    }

    @Test
    void onboardsOrganizationAndAuthorizesItsMembers() throws Exception {
        String hubUi = uniqueId("hub-ui");
        json(post("/api/v1/clients").header("Authorization", bearer(superAdminToken)),
                """
                {"clientId":"%s","name":"Hub UI","clientType":"WEB_APP"}""".formatted(hubUi))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.responseStatus.statusCode").value("201"))
                .andExpect(jsonPath("$.responseStatus.statusDesc").value("Created"))
                .andExpect(jsonPath("$.payload.clientSecret").doesNotExist());

        String code = uniqueId("ACME").toUpperCase();
        String adminEmail = uniqueId("admin") + "@acme.test";
        String orgBody = json(post("/api/v1/organizations").header("Authorization", bearer(platformToken)),
                """
                {"platformId":"%s","orgCode":"%s","legalName":"Acme Energy Pvt Ltd","displayName":"Acme",
                 "admin":{"fullName":"Alice Admin","email":"%s","password":"AlicePassw0rd"}}"""
                        .formatted(platformId, code, adminEmail))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.payload.organization.orgCode").value(code))
                .andExpect(jsonPath("$.payload.admin.roles[0]").value("ADMIN"))
                .andExpect(jsonPath("$.payload.admin.temporaryPassword").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        String orgId = JsonPath.read(orgBody, "$.payload.organization.id");

        String adminToken = login(adminEmail, "AlicePassw0rd", hubUi);
        json(post("/api/v1/auth/validate"), "{\"token\":\"%s\",\"audience\":\"%s\"}".formatted(adminToken, hubUi))
                .andExpect(jsonPath("$.payload.active").value(true))
                .andExpect(jsonPath("$.payload.organizationId").value(orgId))
                .andExpect(jsonPath("$.payload.roles[0]").value("ADMIN"));
        json(post("/api/v1/auth/validate"), "{\"token\":\"%s\",\"audience\":\"other-app\"}".formatted(adminToken))
                .andExpect(jsonPath("$.payload.active").value(false))
                .andExpect(jsonPath("$.payload.reason").value("AUDIENCE_MISMATCH"));

        // The org admin may manage members but not onboard organizations, even in their own platform.
        json(post("/api/v1/organizations").header("Authorization", bearer(adminToken)), "{}")
                .andExpect(status().isBadRequest());
        json(post("/api/v1/organizations").header("Authorization", bearer(adminToken)),
                """
                {"platformId":"%s","orgCode":"NOPE1","legalName":"x","displayName":"x",
                 "admin":{"fullName":"x","email":"x@x.test"}}""".formatted(platformId))
                .andExpect(status().isForbidden());

        String memberEmail = uniqueId("manager") + "@acme.test";
        String memberBody = json(post("/api/v1/organizations/" + orgId + "/members")
                        .header("Authorization", bearer(adminToken)),
                """
                {"fullName":"Bob Manager","email":"%s","roles":["HUB_MANAGER"],"title":"Site lead"}"""
                        .formatted(memberEmail))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.payload.temporaryPassword").isString())
                .andReturn().getResponse().getContentAsString();
        String memberId = JsonPath.read(memberBody, "$.payload.id");
        String temporaryPassword = JsonPath.read(memberBody, "$.payload.temporaryPassword");

        String memberToken = login(memberEmail, temporaryPassword, null);
        authorize(memberToken, orgId, "[\"HUB_MANAGER\"]").andExpect(jsonPath("$.payload.allowed").value(true));
        authorize(memberToken, orgId, "[\"ADMIN\"]")
                .andExpect(jsonPath("$.payload.allowed").value(false))
                .andExpect(jsonPath("$.payload.reason").value("INSUFFICIENT_ROLE"));
        authorize(memberToken, UUID.randomUUID().toString(), "[]")
                .andExpect(jsonPath("$.payload.allowed").value(false))
                .andExpect(jsonPath("$.payload.reason").value("ORGANIZATION_MISMATCH"));

        // A plain member cannot manage members, and cannot see other organizations.
        json(post("/api/v1/organizations/" + orgId + "/members").header("Authorization", bearer(memberToken)),
                """
                {"fullName":"Eve","email":"eve@acme.test","roles":["HUB_MANAGER"]}""")
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/organizations/" + UUID.randomUUID()).header("Authorization", bearer(memberToken)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/organizations/" + orgId + "/members").header("Authorization", bearer(memberToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.payload.totalCount").value(2));

        // Granting a role changes what the member is authorised for.
        json(patch("/api/v1/organizations/" + orgId + "/members/" + memberId)
                        .header("Authorization", bearer(adminToken)),
                "{\"roles\":[\"HUB_MANAGER\",\"HUB_OWNER\"]}")
                .andExpect(jsonPath("$.payload.roles.length()").value(2));
        authorize(memberToken, orgId, "[\"HUB_OWNER\"]").andExpect(jsonPath("$.payload.allowed").value(true));

        // Suspending the member invalidates their existing token immediately.
        json(patch("/api/v1/organizations/" + orgId + "/members/" + memberId)
                        .header("Authorization", bearer(adminToken)),
                "{\"status\":\"SUSPENDED\"}")
                .andExpect(jsonPath("$.payload.status").value("SUSPENDED"));
        json(post("/api/v1/auth/validate"), "{\"token\":\"%s\"}".formatted(memberToken))
                .andExpect(jsonPath("$.payload.active").value(false))
                .andExpect(jsonPath("$.payload.reason").value("MEMBERSHIP_NOT_ACTIVE"));
        json(post("/api/v1/auth/login"), "{\"identifier\":\"%s\",\"password\":\"%s\"}".formatted(memberEmail, temporaryPassword))
                .andExpect(status().isForbidden());

        // The only admin cannot be removed or demoted.
        String adminMemberId = JsonPath.read(orgBody, "$.payload.admin.id");
        mvc.perform(delete("/api/v1/organizations/" + orgId + "/members/" + adminMemberId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.responseStatus.statusDetails[0].code").value("LAST_ADMIN"));

        // Suspending the organization blocks everyone in it; its own platform's admin may do it.
        json(put("/api/v1/organizations/" + orgId + "/status").header("Authorization", bearer(platformToken)),
                "{\"status\":\"SUSPENDED\"}").andExpect(status().isOk());
        json(post("/api/v1/auth/validate"), "{\"token\":\"%s\"}".formatted(adminToken))
                .andExpect(jsonPath("$.payload.reason").value("ORGANIZATION_NOT_ACTIVE"));
    }

    @Test
    void platformHierarchyScopesOrganizationManagementToItsOwnPlatform() throws Exception {
        // A second, unrelated platform and its own admin.
        String otherPlatformAdminEmail = uniqueId("otherplatadmin") + "@other-oem.test";
        String otherPlatformBody = json(post("/api/v1/platforms").header("Authorization", bearer(superAdminToken)),
                """
                {"platformCode":"%s","legalName":"Other OEM Pvt Ltd","displayName":"Other OEM",
                 "admin":{"fullName":"Oscar Platform","email":"%s","password":"OscarPassw0rd"}}"""
                        .formatted(uniqueId("OTHER").toUpperCase(), otherPlatformAdminEmail))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        assertThat((String) JsonPath.read(otherPlatformBody, "$.payload.platform.id")).isNotEqualTo(platformId);
        String otherPlatformToken = login(otherPlatformAdminEmail, "OscarPassw0rd", null);

        // The first platform's organization.
        String orgCode = uniqueId("SCOPE").toUpperCase();
        String orgAdminEmail = uniqueId("scopeorgadmin") + "@acme.test";
        String orgBody = json(post("/api/v1/organizations").header("Authorization", bearer(platformToken)),
                """
                {"platformId":"%s","orgCode":"%s","legalName":"Scope Co","displayName":"Scope",
                 "admin":{"fullName":"Owen Admin","email":"%s","password":"OwenPassw0rd"}}"""
                        .formatted(platformId, orgCode, orgAdminEmail))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String orgId = JsonPath.read(orgBody, "$.payload.organization.id");

        // The other platform's admin cannot see, update or onboard into this organization's platform.
        mvc.perform(get("/api/v1/organizations/" + orgId).header("Authorization", bearer(otherPlatformToken)))
                .andExpect(status().isForbidden());
        json(patch("/api/v1/organizations/" + orgId).header("Authorization", bearer(otherPlatformToken)),
                "{\"displayName\":\"Hijacked\"}")
                .andExpect(status().isForbidden());
        json(post("/api/v1/organizations").header("Authorization", bearer(otherPlatformToken)),
                """
                {"platformId":"%s","orgCode":"NOPE2","legalName":"x","displayName":"x",
                 "admin":{"fullName":"x","email":"nope2@x.test"}}""".formatted(platformId))
                .andExpect(status().isForbidden());
        json(put("/api/v1/organizations/" + orgId + "/status").header("Authorization", bearer(otherPlatformToken)),
                "{\"status\":\"SUSPENDED\"}")
                .andExpect(status().isForbidden());

        // The application super user can reach into any platform's organization.
        mvc.perform(get("/api/v1/organizations/" + orgId).header("Authorization", bearer(superAdminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.payload.orgCode").value(orgCode));

        // The owning platform's own admin may update and read it normally.
        json(patch("/api/v1/organizations/" + orgId).header("Authorization", bearer(platformToken)),
                "{\"displayName\":\"Scope Renamed\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.payload.displayName").value("Scope Renamed"));

        // A platform cannot be onboarded, listed in full, or have its status set by anyone but the super user.
        json(post("/api/v1/platforms").header("Authorization", bearer(platformToken)),
                """
                {"platformCode":"NOPE3","legalName":"x","displayName":"x",
                 "admin":{"fullName":"x","email":"nope3@x.test"}}""")
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/platforms").header("Authorization", bearer(platformToken)))
                .andExpect(status().isForbidden());
        json(put("/api/v1/platforms/" + platformId + "/status").header("Authorization", bearer(platformToken)),
                "{\"status\":\"SUSPENDED\"}")
                .andExpect(status().isForbidden());
        // But the platform's own admin may update its profile and manage its own members.
        json(patch("/api/v1/platforms/" + platformId).header("Authorization", bearer(platformToken)),
                "{\"displayName\":\"Acme OEM Renamed\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.payload.displayName").value("Acme OEM Renamed"));

        String platformUserEmail = uniqueId("platuser") + "@oem.test";
        String platformUserBody = json(post("/api/v1/platforms/" + platformId + "/members")
                        .header("Authorization", bearer(platformToken)),
                """
                {"fullName":"Uma User","email":"%s","password":"UmaPassw0rd","roles":["USER"]}"""
                        .formatted(platformUserEmail))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        assertThat(platformUserBody).contains("\"USER\"");
        String platformUserToken = login(platformUserEmail, "UmaPassw0rd", null);

        // A platform USER (not just ADMIN) may also onboard organizations for the platform.
        json(post("/api/v1/organizations").header("Authorization", bearer(platformUserToken)),
                """
                {"platformId":"%s","orgCode":"%s","legalName":"User Onboarded Co","displayName":"UOC",
                 "admin":{"fullName":"Uma Admin","email":"%s","password":"UoAdminPassw0rd"}}"""
                        .formatted(platformId, uniqueId("UOC").toUpperCase(), uniqueId("uoadmin") + "@uoc.test"))
                .andExpect(status().isCreated());
        // But a platform USER may not change the platform's own profile (admin only).
        json(patch("/api/v1/platforms/" + platformId).header("Authorization", bearer(platformUserToken)),
                "{\"displayName\":\"Hijacked By User\"}")
                .andExpect(status().isForbidden());
    }

    @Test
    void hubScopeReflectsAssignmentsAndRoleRevocationImmediately() throws Exception {
        String adminEmail = uniqueId("scopeadmin") + "@example.test";
        String orgBody = json(post("/api/v1/organizations").header("Authorization", bearer(platformToken)),
                """
                {"platformId":"%s","orgCode":"%s","legalName":"Test","displayName":"Test",
                 "admin":{"fullName":"Admin","email":"%s","password":"AlicePassw0rd"}}"""
                        .formatted(platformId, uniqueId("SC").toUpperCase(), adminEmail))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String org = JsonPath.read(orgBody, "$.payload.organization.id");
        String adminToken = login(adminEmail, "AlicePassw0rd", null);
        String managerEmail = uniqueId("scopemgr") + "@example.test";
        String member = json(post("/api/v1/organizations/" + org + "/members").header("Authorization", bearer(adminToken)),
                """
                {"fullName":"Manager","email":"%s","password":"ManagerPass1","roles":["HUB_MANAGER","HUB_GROUP_MANAGER"]}"""
                        .formatted(managerEmail))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String memberId = JsonPath.read(member, "$.payload.id");
        String managerToken = login(managerEmail, "ManagerPass1", null);
        String hubId = UUID.randomUUID().toString();
        String groupId = UUID.randomUUID().toString();
        String scopeUrl = "/api/v1/organizations/" + org + "/members/" + memberId + "/hub-scope";
        String scope = "{\"hubIds\":[\"%s\"],\"hubGroupIds\":[\"%s\"]}".formatted(hubId, groupId);
        json(put(scopeUrl).header("Authorization", bearer(managerToken)), scope).andExpect(status().isForbidden());
        json(put(scopeUrl).header("Authorization", bearer(adminToken)), scope).andExpect(status().isOk());
        String accessRequest = "{\"token\":\"%s\",\"organizationId\":\"%s\"}".formatted(managerToken, org);
        json(post("/api/v1/auth/hub-access"), accessRequest)
                .andExpect(status().isOk()).andExpect(jsonPath("$.payload.allHubs").value(false))
                .andExpect(jsonPath("$.payload.hubIds[0]").value(hubId))
                .andExpect(jsonPath("$.payload.hubGroupIds[0]").value(groupId));
        json(post("/api/v1/auth/hub-access"),
                "{\"token\":\"%s\",\"organizationId\":\"%s\"}".formatted(managerToken, UUID.randomUUID()))
                .andExpect(status().isForbidden());
        json(patch("/api/v1/organizations/" + org + "/members/" + memberId)
                .header("Authorization", bearer(adminToken)), "{\"roles\":[\"HUB_GROUP_MANAGER\"]}")
                .andExpect(status().isOk());
        json(post("/api/v1/auth/hub-access"), accessRequest)
                .andExpect(jsonPath("$.payload.hubIds.length()").value(0))
                .andExpect(jsonPath("$.payload.hubGroupIds[0]").value(groupId));
        json(patch("/api/v1/organizations/" + org + "/members/" + memberId)
                .header("Authorization", bearer(adminToken)), "{\"roles\":[\"HUB_MANAGER\",\"HUB_GROUP_MANAGER\"]}")
                .andExpect(status().isOk());
        json(post("/api/v1/auth/hub-access"), accessRequest)
                .andExpect(jsonPath("$.payload.hubIds.length()").value(0));
    }

    @Test
    void serviceClientsGetServiceTokensAndHubCanVerifyJwtOffline() throws Exception {
        String clientId = uniqueId("hub-service");
        String body = json(post("/api/v1/clients").header("Authorization", bearer(superAdminToken)),
                """
                {"clientId":"%s","name":"Hub Service","clientType":"SERVICE","scopes":["hub:read","hub:write"]}"""
                        .formatted(clientId))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.payload.clientSecret").isString())
                .andReturn().getResponse().getContentAsString();
        String secret = JsonPath.read(body, "$.payload.clientSecret");

        json(post("/api/v1/auth/client-token"), "{\"clientId\":\"%s\",\"clientSecret\":\"wrong\"}".formatted(clientId))
                .andExpect(status().isUnauthorized());
        String tokenBody = json(post("/api/v1/auth/client-token"),
                "{\"clientId\":\"%s\",\"clientSecret\":\"%s\"}".formatted(clientId, secret))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.payload.scope").value("hub:read hub:write"))
                .andReturn().getResponse().getContentAsString();
        String serviceToken = JsonPath.read(tokenBody, "$.payload.accessToken");

        json(post("/api/v1/auth/validate"), "{\"token\":\"%s\"}".formatted(serviceToken))
                .andExpect(jsonPath("$.payload.active").value(true))
                .andExpect(jsonPath("$.payload.tokenType").value("SERVICE"));
        // Services can read but not administer, and have no user profile.
        mvc.perform(get("/api/v1/users/me").header("Authorization", bearer(serviceToken)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/clients").header("Authorization", bearer(serviceToken)))
                .andExpect(status().isForbidden());

        // Offline verification exactly as a resource server would do with the published JWKS.
        String jwksJson = mvc.perform(get("/.well-known/jwks.json")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JWK jwk = JWKSet.parse(jwksJson).getKeys().get(0);
        assertThat(jwk.isPrivate()).isFalse();
        SignedJWT jwt = SignedJWT.parse(serviceToken);
        assertThat(jwt.getHeader().getKeyID()).isEqualTo(jwk.getKeyID());
        assertThat(jwt.verify(new RSASSAVerifier((RSAKey) jwk))).isTrue();

        // Deactivating the client revokes its tokens at the validate endpoint.
        json(put("/api/v1/clients/" + clientId + "/status").header("Authorization", bearer(superAdminToken)),
                "{\"status\":\"INACTIVE\"}").andExpect(status().isOk());
        json(post("/api/v1/auth/validate"), "{\"token\":\"%s\"}".formatted(serviceToken))
                .andExpect(jsonPath("$.payload.reason").value("CLIENT_NOT_ACTIVE"));
    }

    @Test
    void driversRegisterAndManageVehicles() throws Exception {
        String email = uniqueId("driver") + "@mail.test";
        json(post("/api/v1/auth/register"),
                """
                {"fullName":"Dan Driver","email":"%s","password":"DriverPassw0rd"}""".formatted(email))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.payload.roles[0]").value("DRIVER"))
                .andExpect(jsonPath("$.payload.organizationId").doesNotExist());
        json(post("/api/v1/auth/register"),
                """
                {"fullName":"Dup","email":"%s","password":"DriverPassw0rd"}""".formatted(email))
                .andExpect(status().isConflict());

        String token = login(email, "DriverPassw0rd", null);
        String reg = "KA 01 " + Math.abs(UUID.randomUUID().hashCode() % 9000 + 1000);
        String first = json(post("/api/v1/users/me/vehicles").header("Authorization", bearer(token)),
                """
                {"registrationNumber":"%s","make":"Tata","model":"Nexon EV","batteryCapacityKwh":40.5}""".formatted(reg))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.payload.isDefault").value(true))
                .andExpect(jsonPath("$.payload.registrationNumber").value(reg.replace(" ", "")))
                .andReturn().getResponse().getContentAsString();
        String firstId = JsonPath.read(first, "$.payload.id");

        json(post("/api/v1/users/me/vehicles").header("Authorization", bearer(token)),
                """
                {"registrationNumber":"%s","make":"Tata","model":"Nexon EV"}""".formatted(reg))
                .andExpect(status().isConflict());

        String second = json(post("/api/v1/users/me/vehicles").header("Authorization", bearer(token)),
                """
                {"registrationNumber":"MH12%d","make":"MG","model":"ZS EV","isDefault":true}"""
                        .formatted(Math.abs(UUID.randomUUID().hashCode() % 90000 + 10000)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.payload.isDefault").value(true))
                .andReturn().getResponse().getContentAsString();
        String secondId = JsonPath.read(second, "$.payload.id");
        mvc.perform(get("/api/v1/users/me/vehicles/" + firstId).header("Authorization", bearer(token)))
                .andExpect(jsonPath("$.payload.isDefault").value(false));

        mvc.perform(delete("/api/v1/users/me/vehicles/" + secondId).header("Authorization", bearer(token)))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
        mvc.perform(get("/api/v1/users/me/vehicles").header("Authorization", bearer(token)))
                .andExpect(jsonPath("$.payload.vehicle.length()").value(1))
                .andExpect(jsonPath("$.payload.totalCount").value(1))
                .andExpect(jsonPath("$.payload.vehicle[0].isDefault").value(true));

        // Another user cannot see the vehicle.
        String otherEmail = uniqueId("other") + "@mail.test";
        json(post("/api/v1/auth/register"),
                """
                {"fullName":"Olga","email":"%s","password":"OtherPassw0rd"}""".formatted(otherEmail))
                .andExpect(status().isCreated());
        String otherToken = login(otherEmail, "OtherPassw0rd", null);
        mvc.perform(get("/api/v1/users/me/vehicles/" + firstId).header("Authorization", bearer(otherToken)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/organizations").header("Authorization", bearer(otherToken)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.responseStatus.statusCode").value("403"));
    }

    @Test
    void refreshTokensRotateAndReplayRevokesTheSession() throws Exception {
        String email = uniqueId("refresh") + "@mail.test";
        json(post("/api/v1/auth/register"),
                """
                {"fullName":"Rita","email":"%s","password":"RefreshPassw0rd"}""".formatted(email))
                .andExpect(status().isCreated());
        String loginBody = json(post("/api/v1/auth/login"),
                "{\"identifier\":\"%s\",\"password\":\"RefreshPassw0rd\"}".formatted(email))
                .andReturn().getResponse().getContentAsString();
        String firstRefresh = JsonPath.read(loginBody, "$.payload.refreshToken");

        String rotated = json(post("/api/v1/auth/refresh"), "{\"refreshToken\":\"%s\"}".formatted(firstRefresh))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String secondRefresh = JsonPath.read(rotated, "$.payload.refreshToken");
        assertThat(secondRefresh).isNotEqualTo(firstRefresh);

        json(post("/api/v1/auth/refresh"), "{\"refreshToken\":\"%s\"}".formatted(firstRefresh))
                .andExpect(status().isUnauthorized());
        json(post("/api/v1/auth/refresh"), "{\"refreshToken\":\"%s\"}".formatted(secondRefresh))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void locksCredentialAfterRepeatedFailuresUntilAdminResetsPassword() throws Exception {
        String code = uniqueId("LOCK").toUpperCase();
        String adminEmail = uniqueId("lockadmin") + "@lock.test";
        String orgBody = json(post("/api/v1/organizations").header("Authorization", bearer(platformToken)),
                """
                {"platformId":"%s","orgCode":"%s","legalName":"Lock Org","displayName":"Lock",
                 "admin":{"fullName":"Lena","email":"%s","password":"LenaPassw0rd"}}"""
                        .formatted(platformId, code, adminEmail))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String orgId = JsonPath.read(orgBody, "$.payload.organization.id");
        String adminToken = login(adminEmail, "LenaPassw0rd", null);

        String memberEmail = uniqueId("locked") + "@lock.test";
        String memberBody = json(post("/api/v1/organizations/" + orgId + "/members")
                        .header("Authorization", bearer(adminToken)),
                """
                {"fullName":"Locky","email":"%s","password":"LockyPassw0rd","roles":["HUB_MANAGER"]}""".formatted(memberEmail))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String memberId = JsonPath.read(memberBody, "$.payload.id");

        for (int i = 0; i < 3; i++) {
            json(post("/api/v1/auth/login"), "{\"identifier\":\"%s\",\"password\":\"bad-password\"}".formatted(memberEmail))
                    .andExpect(status().isUnauthorized());
        }
        json(post("/api/v1/auth/login"), "{\"identifier\":\"%s\",\"password\":\"LockyPassw0rd\"}".formatted(memberEmail))
                .andExpect(status().isLocked());

        String reset = mvc.perform(post("/api/v1/organizations/" + orgId + "/members/" + memberId + "/reset-password")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        login(memberEmail, JsonPath.read(reset, "$.payload.temporaryPassword"), null);
    }

    private String login(String identifier, String password, String clientId) throws Exception {
        String client = clientId == null ? "" : ",\"clientId\":\"%s\"".formatted(clientId);
        String body = json(post("/api/v1/auth/login"),
                "{\"identifier\":\"%s\",\"password\":\"%s\"%s}".formatted(identifier, password, client))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.payload.tokenType").value("Bearer"))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.payload.accessToken");
    }

    private ResultActions authorize(String token, String orgId, String requiredRolesJson) throws Exception {
        return json(post("/api/v1/auth/authorize"),
                "{\"token\":\"%s\",\"organizationId\":\"%s\",\"requiredRoles\":%s}".formatted(token, orgId, requiredRolesJson))
                .andExpect(status().isOk());
    }

    private ResultActions json(MockHttpServletRequestBuilder request, String body) throws Exception {
        return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    private static String uniqueId(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
    }
}
