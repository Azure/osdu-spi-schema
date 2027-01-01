package org.opengroup.osdu.schema.stepdefs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.opengroup.osdu.core.test.client.ClientException;
import org.opengroup.osdu.core.test.client.HttpResponse;
import org.opengroup.osdu.core.test.client.model.schema.SchemaModel;
import org.opengroup.osdu.core.test.util.TestFileUtil;
import org.opengroup.osdu.schema.stepdefs.model.SchemaServiceScope;
import org.opengroup.osdu.schema.util.ErrorResponseAssertions;
import org.opengroup.osdu.schema.util.SchemaClientExceptionSupport;
import org.opengroup.osdu.schema.util.TenantResolver;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.inject.Inject;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

public class SchemaServiceStepDef_DELETE {

    private static final Logger LOGGER = Logger.getLogger(Logger.GLOBAL_LOGGER_NAME);

    @Inject
    private SchemaServiceScope context;

    @Given("I create a fresh development schema with {string} and data-partition-id as {string}")
    public void i_create_a_fresh_development_schema_with_string_and_data_partition_id_as_string(
            String inputPayload, String tenant) throws IOException {
        final String finalTenant = TenantResolver.resolveTenant(tenant);
        String body = TestFileUtil.readClasspathResource(inputPayload);
        JsonElement jsonBody = new Gson().fromJson(body, JsonElement.class);
        int currentMajorVersion = Integer.parseInt(context.getSchemaVersionMajor());
        int currentMinorVersion = Integer.parseInt(context.getSchemaVersionMinor());
        int nextPatchVersion = Integer.parseInt(context.getSchemaVersionPatch()) + 1;
        String id = "SchemaSanityTest:testSource:testEntity:" + currentMajorVersion + "."
                + currentMinorVersion + "." + nextPatchVersion;
        updateIdentityInJsonBody(jsonBody, currentMajorVersion, currentMinorVersion, nextPatchVersion, id);
        jsonBody.getAsJsonObject().getAsJsonObject("schemaInfo").getAsJsonObject().remove("status");
        jsonBody.getAsJsonObject().getAsJsonObject("schemaInfo").getAsJsonObject().addProperty("status", "DEVELOPMENT");
        context.setSchemaIdFromInputPayload(id);
        context.setSchemaVersionPatch(String.valueOf(nextPatchVersion));
        SchemaModel schema = SchemaClientExceptionSupport.buildModel(jsonBody);
        try {
            HttpResponse<SchemaModel> response = context.getSchemaClient().createAndGetInfo(
                    schema, Map.of("data-partition-id", finalTenant));
            assertTrue("Expected 200 or 201 but got " + response.statusCode(),
                    response.statusCode() == 200 || response.statusCode() == 201);
        } catch (ClientException e) {
            String errorDetail = e.getError() != null ? new Gson().toJson(e.getError()) : "(no body)";
            String msg = "Background POST /schema [" + id + "] failed: HTTP " + e.getStatusCode() + " " + errorDetail;
            LOGGER.log(Level.SEVERE, msg);
            throw new AssertionError(msg, e);
        }
    }

    @Given("I mark the last created schema as {string} with {string} and data-partition-id as {string}")
    public void i_mark_the_last_created_schema_as_string_with_string_and_data_partition_id_as_string(
            String status, String inputPayload, String tenant) throws IOException {
        final String finalTenant = TenantResolver.resolveTenant(tenant);
        String body = TestFileUtil.readClasspathResource(inputPayload);
        JsonElement jsonBody = new Gson().fromJson(body, JsonElement.class);
        int majorVersion = Integer.parseInt(context.getSchemaVersionMajor());
        int minorVersion = Integer.parseInt(context.getSchemaVersionMinor());
        int patchVersion = Integer.parseInt(context.getSchemaVersionPatch());
        String id = context.getSchemaIdFromInputPayload();
        updateIdentityInJsonBody(jsonBody, majorVersion, minorVersion, patchVersion, id);
        jsonBody.getAsJsonObject().getAsJsonObject("schemaInfo").getAsJsonObject().remove("status");
        jsonBody.getAsJsonObject().getAsJsonObject("schemaInfo").getAsJsonObject().addProperty("status", status);
        SchemaModel schema = SchemaClientExceptionSupport.buildModel(jsonBody);
        try {
            HttpResponse<SchemaModel> response = context.getSchemaClient().createAndGetInfo(
                    schema, Map.of("data-partition-id", finalTenant));
            assertTrue("Expected 200 when marking schema as " + status + " but got " + response.statusCode(),
                    response.statusCode() == 200);
            context.setLastStatusCode(response.statusCode());
        } catch (ClientException e) {
            String errorDetail = e.getError() != null ? new Gson().toJson(e.getError()) : "(no body)";
            String msg = "PUT /schema mark as " + status + " [" + id + "] failed: HTTP "
                    + e.getStatusCode() + " " + errorDetail;
            LOGGER.log(Level.SEVERE, msg);
            throw new AssertionError(msg, e);
        }
    }

    @When("I hit schema service DELETE API with the last created schema id and data-partition-id as {string}")
    public void i_hit_schema_service_delete_api_with_the_last_created_schema_id_and_data_partition_id_as_string(
            String tenant) {
        final String finalTenant = TenantResolver.resolveTenant(tenant);
        Map<String, String> headers = Map.of("data-partition-id", finalTenant);
        SchemaClientExceptionSupport.tryRun(context, () -> {
            HttpResponse<Void> response = context.getSchemaClient().deleteSchema(
                    context.getSchemaIdFromInputPayload(), headers);
            context.setLastStatusCode(response.statusCode());
        });
    }

    @When("I hit schema service DELETE API with schema id {string} and data-partition-id as {string}")
    public void i_hit_schema_service_delete_api_with_schema_id_string_and_data_partition_id_as_string(
            String schemaId, String tenant) {
        final String finalTenant = TenantResolver.resolveTenant(tenant);
        Map<String, String> headers = Map.of("data-partition-id", finalTenant);
        SchemaClientExceptionSupport.tryRun(context, () -> {
            HttpResponse<Void> response = context.getSchemaClient().deleteSchema(schemaId, headers);
            context.setLastStatusCode(response.statusCode());
        });
    }

    @Then("the schema delete service should respond back with status code {string}")
    public void the_schema_delete_service_should_respond_back_with_status_code_string(String code) {
        assertEquals(Integer.parseInt(code), context.getLastStatusCode());
    }

    @Then("the deleted schema is no longer retrievable with status {string}")
    public void the_deleted_schema_is_no_longer_retrievable_with_status_string(String expectedStatus) {
        assertGetLastCreatedSchemaStatus(expectedStatus);
    }

    @Then("the last created schema is still retrievable with status {string}")
    public void the_last_created_schema_is_still_retrievable_with_status_string(String expectedStatus) {
        assertGetLastCreatedSchemaStatus(expectedStatus);
    }

    @Given("I save the last created schema id as {string}")
    public void i_save_the_last_created_schema_id_as_string(String key) {
        String id = context.getSchemaIdFromInputPayload();
        assertNotNull("Last created schema id must be set before saving", id);
        context.getSchemaRefMap().put(key, id);
    }

    @Given("I create a development schema referencing saved schema {string} with {string} and data-partition-id as {string}")
    public void i_create_a_development_schema_referencing_saved_schema_with_string_and_data_partition_id_as_string(
            String savedKey, String inputPayload, String tenant) throws IOException {
        final String finalTenant = TenantResolver.resolveTenant(tenant);
        String referencedId = context.getSchemaRefMap().get(savedKey);
        assertNotNull("Saved schema id '" + savedKey + "' must be set", referencedId);
        String body = TestFileUtil.readClasspathResource(inputPayload);
        JsonElement jsonBody = new Gson().fromJson(body, JsonElement.class);
        // Separate entityType so POST is not validated as a patch evolution of abstract (A).
        String entityType = "testEntityDeleteRefDep" + (int) (Math.random() * 100000);
        int majorVersion = 1;
        int minorVersion = 0;
        int patchVersion = 0;
        String id = "SchemaSanityTest:testSource:" + entityType + ":" + majorVersion + "."
                + minorVersion + "." + patchVersion;
        updateIdentityInJsonBody(jsonBody, majorVersion, minorVersion, patchVersion, id);
        JsonObject schemaIdentity = jsonBody.getAsJsonObject().getAsJsonObject("schemaInfo")
                .getAsJsonObject("schemaIdentity");
        schemaIdentity.remove("entityType");
        schemaIdentity.addProperty("entityType", entityType);
        jsonBody.getAsJsonObject().getAsJsonObject("schemaInfo").remove("status");
        jsonBody.getAsJsonObject().getAsJsonObject("schemaInfo").addProperty("status", "DEVELOPMENT");
        setSchemaRefToId(jsonBody, referencedId);
        context.setSchemaIdFromInputPayload(id);
        SchemaModel schema = SchemaClientExceptionSupport.buildModel(jsonBody);
        try {
            HttpResponse<SchemaModel> response = context.getSchemaClient().createAndGetInfo(
                    schema, Map.of("data-partition-id", finalTenant));
            assertTrue("Expected 200 or 201 but got " + response.statusCode(),
                    response.statusCode() == 200 || response.statusCode() == 201);
        } catch (ClientException e) {
            String errorDetail = e.getError() != null ? new Gson().toJson(e.getError()) : "(no body)";
            String msg = "POST /schema dependent [" + id + "] $ref=" + referencedId
                    + " failed: HTTP " + e.getStatusCode() + " " + errorDetail;
            LOGGER.log(Level.SEVERE, msg);
            throw new AssertionError(msg, e);
        }
    }

    @When("I hit schema service DELETE API with saved schema id {string} and data-partition-id as {string}")
    public void i_hit_schema_service_delete_api_with_saved_schema_id_and_data_partition_id_as_string(
            String savedKey, String tenant) {
        final String finalTenant = TenantResolver.resolveTenant(tenant);
        String schemaId = context.getSchemaRefMap().get(savedKey);
        assertNotNull("Saved schema id '" + savedKey + "' must be set", schemaId);
        Map<String, String> headers = Map.of("data-partition-id", finalTenant);
        SchemaClientExceptionSupport.tryRun(context, () -> {
            HttpResponse<Void> response = context.getSchemaClient().deleteSchema(schemaId, headers);
            context.setLastStatusCode(response.statusCode());
        });
    }

    @Then("the schema delete error message should contain the last created schema id")
    public void the_schema_delete_error_message_should_contain_the_last_created_schema_id() {
        ClientException exception = context.getLastClientException();
        assertNotNull("Expected ClientException from failed DELETE", exception);
        ErrorResponseAssertions.assertErrorMessageContains(
                context.getSchemaIdFromInputPayload(), exception);
    }

    @When("I hit schema service GET references API with saved schema id {string} and data-partition-id as {string}")
    public void i_hit_schema_service_get_references_api_with_saved_schema_id_and_data_partition_id_as_string(
            String savedKey, String tenant) {
        final String finalTenant = TenantResolver.resolveTenant(tenant);
        String schemaId = context.getSchemaRefMap().get(savedKey);
        assertNotNull("Saved schema id '" + savedKey + "' must be set", schemaId);
        Map<String, String> headers = Map.of("data-partition-id", finalTenant);
        HttpResponse<String> response = context.getSchemaClient().getSchemaReferences(schemaId, headers);
        context.setLastStatusCode(response.statusCode());
        context.setLastStringResponseBody(response.body());
    }

    @When("I hit schema service GET references API with the last created schema id and data-partition-id as {string}")
    public void i_hit_schema_service_get_references_api_with_the_last_created_schema_id_and_data_partition_id_as_string(
            String tenant) {
        final String finalTenant = TenantResolver.resolveTenant(tenant);
        Map<String, String> headers = Map.of("data-partition-id", finalTenant);
        HttpResponse<String> response = context.getSchemaClient().getSchemaReferences(
                context.getSchemaIdFromInputPayload(), headers);
        context.setLastStatusCode(response.statusCode());
        context.setLastStringResponseBody(response.body());
    }

    @When("I hit schema service GET references API with schema id {string} and data-partition-id as {string}")
    public void i_hit_schema_service_get_references_api_with_schema_id_string_and_data_partition_id_as_string(
            String schemaId, String tenant) {
        final String finalTenant = TenantResolver.resolveTenant(tenant);
        Map<String, String> headers = Map.of("data-partition-id", finalTenant);
        HttpResponse<String> response = context.getSchemaClient().getSchemaReferences(schemaId, headers);
        context.setLastStatusCode(response.statusCode());
        context.setLastStringResponseBody(response.body());
    }

    @Then("the schema references service should respond back with status code {string}")
    public void the_schema_references_service_should_respond_back_with_status_code_string(String code) {
        assertEquals(Integer.parseInt(code), context.getLastStatusCode());
    }

    @Then("the schema references response id should be saved schema {string}")
    public void the_schema_references_response_id_should_be_saved_schema_string(String savedKey) {
        String expectedId = context.getSchemaRefMap().get(savedKey);
        assertNotNull("Saved schema id '" + savedKey + "' must be set", expectedId);
        JsonObject body = new Gson().fromJson(context.getLastStringResponseBody(), JsonObject.class);
        assertEquals(expectedId, body.get("id").getAsString());
    }

    @Then("the schema references response should contain the last created schema id")
    public void the_schema_references_response_should_contain_the_last_created_schema_id() {
        String dependentId = context.getSchemaIdFromInputPayload();
        assertNotNull("Last created schema id must be set", dependentId);
        JsonObject body = new Gson().fromJson(context.getLastStringResponseBody(), JsonObject.class);
        assertTrue("Expected referencingSchemaIds to contain " + dependentId,
                body.getAsJsonArray("referencingSchemaIds").toString().contains(dependentId));
    }

    @Then("the schema references response should have an empty referencingSchemaIds list")
    public void the_schema_references_response_should_have_an_empty_referencingschemaids_list() {
        JsonObject body = new Gson().fromJson(context.getLastStringResponseBody(), JsonObject.class);
        assertEquals(0, body.getAsJsonArray("referencingSchemaIds").size());
        assertEquals(context.getSchemaIdFromInputPayload(), body.get("id").getAsString());
    }

    @Then("the saved schema {string} is still retrievable with status {string} and data-partition-id as {string}")
    public void the_saved_schema_is_still_retrievable_with_status_and_data_partition_id(
            String savedKey, String expectedStatus, String tenant) {
        final String finalTenant = TenantResolver.resolveTenant(tenant);
        String schemaId = context.getSchemaRefMap().get(savedKey);
        assertNotNull("Saved schema id '" + savedKey + "' must be set", schemaId);
        Map<String, String> headers = Map.of("data-partition-id", finalTenant);
        SchemaClientExceptionSupport.tryRun(context, () -> {
            HttpResponse<SchemaModel> response = context.getSchemaClient().getSchema(schemaId, headers);
            context.setLastStatusCode(response.statusCode());
        });
        assertEquals(Integer.parseInt(expectedStatus), context.getLastStatusCode());
    }

    private void setSchemaRefToId(JsonElement jsonBody, String referencedId) {
        JsonObject schema = jsonBody.getAsJsonObject().getAsJsonObject("schema");
        if (schema == null) {
            return;
        }
        JsonObject properties = schema.getAsJsonObject("properties");
        if (properties == null) {
            return;
        }
        JsonObject spatialLocation = properties.getAsJsonObject("SpatialLocation");
        if (spatialLocation != null) {
            spatialLocation.remove("$ref");
            spatialLocation.addProperty("$ref", referencedId);
        }
    }

    private void assertGetLastCreatedSchemaStatus(String expectedStatus) {
        Map<String, String> headers = Map.of("data-partition-id", context.getCurrentPartitionId());
        SchemaClientExceptionSupport.tryRun(context, () -> {
            HttpResponse<SchemaModel> response = context.getSchemaClient().getSchema(
                    context.getSchemaIdFromInputPayload(), headers);
            context.setLastStatusCode(response.statusCode());
        });
        assertEquals(Integer.parseInt(expectedStatus), context.getLastStatusCode());
    }

    private void updateIdentityInJsonBody(JsonElement jsonBody, int majorVersion, int minorVersion,
                                          int patchVersion, String id) {
        jsonBody.getAsJsonObject().getAsJsonObject("schemaInfo").get("schemaIdentity").getAsJsonObject()
                .remove("schemaVersionMajor");
        jsonBody.getAsJsonObject().getAsJsonObject("schemaInfo").get("schemaIdentity").getAsJsonObject()
                .addProperty("schemaVersionMajor", majorVersion);
        jsonBody.getAsJsonObject().getAsJsonObject("schemaInfo").get("schemaIdentity").getAsJsonObject()
                .remove("schemaVersionMinor");
        jsonBody.getAsJsonObject().getAsJsonObject("schemaInfo").get("schemaIdentity").getAsJsonObject()
                .addProperty("schemaVersionMinor", minorVersion);
        jsonBody.getAsJsonObject().getAsJsonObject("schemaInfo").get("schemaIdentity").getAsJsonObject()
                .remove("schemaVersionPatch");
        jsonBody.getAsJsonObject().getAsJsonObject("schemaInfo").get("schemaIdentity").getAsJsonObject()
                .addProperty("schemaVersionPatch", patchVersion);
        jsonBody.getAsJsonObject().getAsJsonObject("schemaInfo").get("schemaIdentity").getAsJsonObject()
                .remove("id");
        jsonBody.getAsJsonObject().getAsJsonObject("schemaInfo").get("schemaIdentity").getAsJsonObject()
                .addProperty("id", id);
    }
}
