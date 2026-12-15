package org.opengroup.osdu.schema.swagger;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.opengroup.osdu.core.common.model.http.DpsHeaders;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.customizers.OperationCustomizer;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.tags.Tag;

@ExtendWith(MockitoExtension.class)
class SwaggerDocumentationConfigTest {

    @Spy
    private SwaggerConfigurationProperties configurationProperties = new SwaggerConfigurationProperties();

    @InjectMocks
    private SwaggerDocumentationConfig config;

    @BeforeEach
    void setUp() {
        configurationProperties.setApiTitle("Schema Service");
        configurationProperties.setApiDescription("Schema service API");
        configurationProperties.setApiVersion("1.0.0");
        configurationProperties.setApiContactName("OSDU");
        configurationProperties.setApiContactEmail("dev@opengroup.org");
        configurationProperties.setApiLicenseName("Apache 2.0");
        configurationProperties.setApiLicenseUrl("https://www.apache.org/licenses/LICENSE-2.0.html");
        configurationProperties.setApiServerUrl("/api/schema-service/v1");
    }

    @Test
    void customOpenAPI_publishesBearerSecurityInfoAndTags() {
        OpenAPI openAPI = config.customOpenAPI();

        SecurityScheme scheme = openAPI.getComponents().getSecuritySchemes().get("Authorization");
        assertEquals(SecurityScheme.Type.HTTP, scheme.getType());
        assertEquals("bearer", scheme.getScheme());
        assertEquals(SecurityScheme.In.HEADER, scheme.getIn());
        assertTrue(openAPI.getSecurity().get(0).containsKey("Authorization"));

        assertEquals("Schema Service", openAPI.getInfo().getTitle());
        assertEquals("1.0.0", openAPI.getInfo().getVersion());
        assertEquals("Apache 2.0", openAPI.getInfo().getLicense().getName());
        assertEquals("dev@opengroup.org", openAPI.getInfo().getContact().getEmail());
        assertEquals(List.of("schema-api", "system-schema-api", "info"),
                openAPI.getTags().stream().map(Tag::getName).toList());
    }

    @Test
    void customOpenAPI_usesConfiguredServerUrl_whenFullUrlDisabled() {
        configurationProperties.setApiServerFullUrlEnabled(false);

        OpenAPI openAPI = config.customOpenAPI();

        assertEquals(1, openAPI.getServers().size());
        assertEquals("/api/schema-service/v1", openAPI.getServers().get(0).getUrl());
    }

    @Test
    void customOpenAPI_leavesServersToSpringdoc_whenFullUrlEnabled() {
        configurationProperties.setApiServerFullUrlEnabled(true);

        assertNull(config.customOpenAPI().getServers());
    }

    @Test
    void schemaRequestObjectCustomizer_forcesSchemaPropertyToObjectType() {
        // springdoc renders SchemaRequest.schema as a string because of its string example
        Schema<?> schemaProperty = new StringSchema().example("{}");
        Schema<?> schemaInfoProperty = new Schema<>().$ref("#/components/schemas/SchemaInfo");
        Schema<?> schemaRequest = new ObjectSchema()
                .addProperty("schemaInfo", schemaInfoProperty)
                .addProperty("schema", schemaProperty);
        Schema<?> otherSchema = new StringSchema();
        OpenAPI openApi = openApiWithSchemas(Map.of("SchemaRequest", schemaRequest, "Other", otherSchema));

        customizer().customise(openApi);

        assertEquals("object", schemaProperty.getType());
        assertEquals(Set.of("object"), schemaProperty.getTypes());
        assertSame(schemaInfoProperty, schemaRequest.getProperties().get("schemaInfo"));
        assertEquals("#/components/schemas/SchemaInfo", schemaInfoProperty.get$ref());
        assertNull(schemaInfoProperty.getType());
        assertEquals("string", otherSchema.getType());
    }

    @Test
    void schemaRequestObjectCustomizer_ignoresOpenApiWithoutComponents() {
        OpenAPI openApi = new OpenAPI();

        assertDoesNotThrow(() -> customizer().customise(openApi));
        assertNull(openApi.getComponents());
    }

    @Test
    void schemaRequestObjectCustomizer_ignoresComponentsWithoutSchemas() {
        OpenAPI openApi = new OpenAPI().components(new Components());

        assertDoesNotThrow(() -> customizer().customise(openApi));
        assertNull(openApi.getComponents().getSchemas());
    }

    @Test
    void schemaRequestObjectCustomizer_ignoresDocumentWithoutSchemaRequest() {
        Schema<?> otherSchema = new ObjectSchema().addProperty("schema", new StringSchema());
        OpenAPI openApi = openApiWithSchemas(Map.of("SchemaInfo", otherSchema));

        customizer().customise(openApi);

        assertEquals("string", ((Schema<?>) otherSchema.getProperties().get("schema")).getType());
        assertFalse(openApi.getComponents().getSchemas().containsKey("SchemaRequest"));
    }

    @Test
    void schemaRequestObjectCustomizer_ignoresSchemaRequestWithoutProperties() {
        Schema<?> schemaRequest = new ObjectSchema();
        OpenAPI openApi = openApiWithSchemas(Map.of("SchemaRequest", schemaRequest));

        customizer().customise(openApi);

        assertNull(schemaRequest.getProperties());
        assertEquals("object", schemaRequest.getType());
    }

    @Test
    void schemaRequestObjectCustomizer_ignoresSchemaRequestWithoutSchemaProperty() {
        Schema<?> schemaInfoProperty = new StringSchema();
        Schema<?> schemaRequest = new ObjectSchema().addProperty("schemaInfo", schemaInfoProperty);
        OpenAPI openApi = openApiWithSchemas(Map.of("SchemaRequest", schemaRequest));

        customizer().customise(openApi);

        assertEquals(Set.of("schemaInfo"), schemaRequest.getProperties().keySet());
        assertEquals("string", schemaInfoProperty.getType());
    }

    @Test
    void operationCustomizer_addsRequiredDataPartitionHeader_toSchemaApiOperations() {
        Operation operation = new Operation().addTagsItem("schema-api");

        Operation customized = operationCustomizer().customize(operation, null);

        assertEquals(1, customized.getParameters().size());
        Parameter header = customized.getParameters().get(0);
        assertEquals(DpsHeaders.DATA_PARTITION_ID, header.getName());
        assertEquals("header", header.getIn());
        assertTrue(header.getRequired());
    }

    @Test
    void operationCustomizer_leavesOtherOperationsUntouched() {
        Operation operation = new Operation().addTagsItem("info");

        Operation customized = operationCustomizer().customize(operation, null);

        assertSame(operation, customized);
        assertNull(customized.getParameters());
    }

    private OpenApiCustomizer customizer() {
        return config.schemaRequestObjectCustomizer();
    }

    private OperationCustomizer operationCustomizer() {
        return config.customize();
    }

    @SuppressWarnings("rawtypes")
    private static OpenAPI openApiWithSchemas(Map<String, Schema<?>> schemas) {
        Map<String, Schema> componentSchemas = new LinkedHashMap<>(schemas);
        return new OpenAPI().components(new Components().schemas(componentSchemas));
    }
}
