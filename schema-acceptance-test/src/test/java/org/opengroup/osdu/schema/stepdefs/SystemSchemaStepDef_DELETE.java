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
import org.opengroup.osdu.schema.util.SchemaClientExceptionSupport;
import org.opengroup.osdu.schema.util.TenantResolver;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.inject.Inject;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

public class SystemSchemaStepDef_DELETE {

    private static final Logger LOGGER = Logger.getLogger(Logger.GLOBAL_LOGGER_NAME);

    @Inject
    private SchemaServiceScope context;

    /** Headers for system API calls — clears the auto-injected data-partition-id. */
    private Map<String, String> systemHeaders() {
        return Map.of("data-partition-id", "");
    }

    @Given("I mark the last created system schema as {string} with {string}")
    public void i_mark_the_last_created_system_schema_as_string_with_string(
            String status, String inputPayload) throws IOException {
        String schemaId = context.getSchemaIdFromInputPayload();
        assertTrue("Last created system schema id must be set", schemaId != null && !schemaId.isEmpty());
        String[] parts = schemaId.split(":");
        assertTrue("Unexpected schema id format: " + schemaId, parts.length == 4);
        String[] versions = parts[3].split("\\.");
        assertTrue("Unexpected version in schema id: " + schemaId, versions.length == 3);

        String body = TestFileUtil.readClasspathResource(inputPayload);
        JsonElement jsonBody = new Gson().fromJson(body, JsonElement.class);
        jsonBody.getAsJsonObject().getAsJsonObject("schemaInfo").get("schemaIdentity")
                .getAsJsonObject().addProperty("authority", parts[0]);
        jsonBody.getAsJsonObject().getAsJsonObject("schemaInfo").get("schemaIdentity")
                .getAsJsonObject().addProperty("source", parts[1]);
        jsonBody.getAsJsonObject().getAsJsonObject("schemaInfo").get("schemaIdentity")
                .getAsJsonObject().addProperty("entityType", parts[2]);
        jsonBody.getAsJsonObject().getAsJsonObject("schemaInfo").get("schemaIdentity")
                .getAsJsonObject().addProperty("schemaVersionMajor", Integer.parseInt(versions[0]));
        jsonBody.getAsJsonObject().getAsJsonObject("schemaInfo").get("schemaIdentity")
                .getAsJsonObject().addProperty("schemaVersionMinor", Integer.parseInt(versions[1]));
        jsonBody.getAsJsonObject().getAsJsonObject("schemaInfo").get("schemaIdentity")
                .getAsJsonObject().addProperty("schemaVersionPatch", Integer.parseInt(versions[2]));
        jsonBody.getAsJsonObject().getAsJsonObject("schemaInfo").get("schemaIdentity")
                .getAsJsonObject().addProperty("id", schemaId);
        jsonBody.getAsJsonObject().getAsJsonObject("schemaInfo").remove("status");
        jsonBody.getAsJsonObject().getAsJsonObject("schemaInfo").addProperty("status", status);

        SchemaModel schema = SchemaClientExceptionSupport.buildModel(jsonBody);
        SchemaClientExceptionSupport.tryRun(context, () -> {
            HttpResponse<SchemaModel> response = context.getSchemaClient().createSystemSchemaAndGetInfo(
                    schema, systemHeaders());
            context.setLastStatusCode(response.statusCode());
        });
        assertEquals("Expected 200 when marking system schema as " + status,
                200, context.getLastStatusCode());
    }

    @When("I hit system schema DELETE API with the last created schema id")
    public void i_hit_system_schema_delete_api_with_the_last_created_schema_id() {
        String schemaId = context.getSchemaIdFromInputPayload();
        SchemaClientExceptionSupport.tryRun(context, () -> {
            HttpResponse<Void> response = context.getSchemaClient().deleteSystemSchema(
                    schemaId, systemHeaders());
            context.setLastStatusCode(response.statusCode());
        });
    }

    @When("I hit system schema DELETE API with schema id {string}")
    public void i_hit_system_schema_delete_api_with_schema_id_string(String schemaId) {
        SchemaClientExceptionSupport.tryRun(context, () -> {
            HttpResponse<Void> response = context.getSchemaClient().deleteSystemSchema(
                    schemaId, systemHeaders());
            context.setLastStatusCode(response.statusCode());
        });
    }

    @When("I hit system schema DELETE API with saved schema id {string}")
    public void i_hit_system_schema_delete_api_with_saved_schema_id_string(String savedKey) {
        String schemaId = context.getSchemaRefMap().get(savedKey);
        assertNotNull("Saved schema id '" + savedKey + "' must be set", schemaId);
        SchemaClientExceptionSupport.tryRun(context, () -> {
            HttpResponse<Void> response = context.getSchemaClient().deleteSystemSchema(
                    schemaId, systemHeaders());
            context.setLastStatusCode(response.statusCode());
        });
    }

    @Then("the system schema delete service should respond back with status code {string}")
    public void the_system_schema_delete_service_should_respond_back_with_status_code_string(
            String code) {
        assertEquals(Integer.parseInt(code), context.getLastStatusCode());
    }

    @Then("the deleted system schema is no longer retrievable with status {string} and data-partition-id as {string}")
    public void the_deleted_system_schema_is_no_longer_retrievable_with_status_string_and_data_partition_id_as_string(
            String expectedStatus, String tenant) {
        String partition = TenantResolver.resolveTenant(tenant);
        Map<String, String> headers = Map.of("data-partition-id", partition);
        SchemaClientExceptionSupport.tryRun(context, () -> {
            HttpResponse<SchemaModel> response = context.getSchemaClient().getSchema(
                    context.getSchemaIdFromInputPayload(), headers);
            context.setLastStatusCode(response.statusCode());
        });
        assertEquals(Integer.parseInt(expectedStatus), context.getLastStatusCode());
    }

    @Given("I create a development system schema referencing saved schema {string} with {string}")
    public void i_create_a_development_system_schema_referencing_saved_schema_with_string(
            String savedKey, String inputPayload) throws IOException {
        String referencedId = context.getSchemaRefMap().get(savedKey);
        assertNotNull("Saved schema id '" + savedKey + "' must be set", referencedId);
        String body = TestFileUtil.readClasspathResource(inputPayload);
        JsonElement jsonBody = new Gson().fromJson(body, JsonElement.class);
        // Separate entityType so PUT is not validated as a patch evolution of abstract (A).
        String entityType = "testEntitySysDeleteRefDep" + (int) (Math.random() * 100000);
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
            HttpResponse<SchemaModel> response = context.getSchemaClient().createSystemSchemaAndGetInfo(
                    schema, systemHeaders());
            assertTrue("Expected 200 or 201 but got " + response.statusCode(),
                    response.statusCode() == 200 || response.statusCode() == 201);
        } catch (ClientException e) {
            String errorDetail = e.getError() != null ? new Gson().toJson(e.getError()) : "(no body)";
            String msg = "PUT /schemas/system dependent [" + id + "] $ref=" + referencedId
                    + " failed: HTTP " + e.getStatusCode() + " " + errorDetail;
            LOGGER.log(Level.SEVERE, msg);
            throw new AssertionError(msg, e);
        }
    }

    @When("I hit system schema GET references API with saved schema id {string}")
    public void i_hit_system_schema_get_references_api_with_saved_schema_id_string(
            String savedKey) {
        String schemaId = context.getSchemaRefMap().get(savedKey);
        assertNotNull("Saved schema id '" + savedKey + "' must be set", schemaId);
        HttpResponse<String> response = context.getSchemaClient().getSystemSchemaReferences(
                schemaId, systemHeaders());
        context.setLastStatusCode(response.statusCode());
        context.setLastStringResponseBody(response.body());
    }

    @When("I hit system schema GET references API with the last created schema id")
    public void i_hit_system_schema_get_references_api_with_the_last_created_schema_id() {
        HttpResponse<String> response = context.getSchemaClient().getSystemSchemaReferences(
                context.getSchemaIdFromInputPayload(), systemHeaders());
        context.setLastStatusCode(response.statusCode());
        context.setLastStringResponseBody(response.body());
    }

    @When("I hit system schema GET references API with schema id {string}")
    public void i_hit_system_schema_get_references_api_with_schema_id_string(String schemaId) {
        HttpResponse<String> response = context.getSchemaClient().getSystemSchemaReferences(
                schemaId, systemHeaders());
        context.setLastStatusCode(response.statusCode());
        context.setLastStringResponseBody(response.body());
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
