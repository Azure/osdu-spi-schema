package org.opengroup.osdu.schema.api;

import tools.jackson.core.JacksonException;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.opengroup.osdu.schema.enums.SchemaScope;
import org.opengroup.osdu.schema.enums.SchemaStatus;
import org.opengroup.osdu.schema.exceptions.ApplicationException;
import org.opengroup.osdu.schema.exceptions.BadRequestException;
import org.opengroup.osdu.schema.exceptions.NotFoundException;
import org.opengroup.osdu.schema.model.SchemaIdentity;
import org.opengroup.osdu.schema.model.SchemaInfo;
import org.opengroup.osdu.schema.model.SchemaReferencesResponse;
import org.opengroup.osdu.schema.model.SchemaRequest;
import org.opengroup.osdu.schema.model.SchemaUpsertResponse;

import java.util.List;
import org.opengroup.osdu.schema.service.ISchemaService;
import org.springframework.http.HttpStatus;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.opengroup.osdu.core.common.feature.IFeatureFlag;
import org.opengroup.osdu.core.common.model.http.AppException;
import org.opengroup.osdu.schema.constants.SchemaConstants;
import org.springframework.http.ResponseEntity;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
public class SystemSchemaControllerTest {

    @Mock
    ISchemaService schemaService;

    @Mock
    IFeatureFlag featureFlag;

    @InjectMocks
    SystemSchemaController systemSchemaController;

    private SchemaRequest schemaRequest;
    
    @Test
    public void testUpsertSchema_update() throws ApplicationException, BadRequestException {
        schemaRequest = getSchemaRequestObject();

        when(schemaService.upsertSystemSchema(schemaRequest)).thenReturn(getSchemaUpsertResponse_Updated());
        assertNotNull(systemSchemaController.upsertSystemSchema(schemaRequest));

    }

    @Test
    public void testUpsertSchema_create() throws ApplicationException, BadRequestException {
        schemaRequest = getSchemaRequestObject();

        when(schemaService.upsertSystemSchema(schemaRequest)).thenReturn(getSchemaUpsertResponse_Created());
        assertNotNull(systemSchemaController.upsertSystemSchema(schemaRequest));

    }

    @Test
    public void testUpsertSchema_Failed() throws ApplicationException, BadRequestException {
        schemaRequest = getSchemaRequestObject();

        when(schemaService.upsertSystemSchema(schemaRequest)).thenThrow(BadRequestException.class);
        assertThrows(BadRequestException.class, () -> systemSchemaController.upsertSystemSchema(schemaRequest));
    }

    @Test
    public void testDeleteSystemSchema_SuccessScenario()
            throws ApplicationException, NotFoundException, BadRequestException {
        String schemaId = "osdu:wks:wellbore:1.0.0";
        when(featureFlag.isFeatureEnabled(SchemaConstants.SCHEMA_DELETE_FEATURE_NAME)).thenReturn(true);
        doNothing().when(schemaService).deleteSystemSchema(schemaId);
        ResponseEntity<Void> response = systemSchemaController.deleteSystemSchema(schemaId);
        assertEquals(HttpStatus.NO_CONTENT, response.getStatusCode());
        verify(schemaService).deleteSystemSchema(schemaId);
    }

    @Test
    public void testDeleteSystemSchema_FeatureFlagDisabled_Returns405()
            throws ApplicationException, NotFoundException, BadRequestException {
        String schemaId = "osdu:wks:wellbore:1.0.0";
        when(featureFlag.isFeatureEnabled(SchemaConstants.SCHEMA_DELETE_FEATURE_NAME)).thenReturn(false);
        AppException ex = assertThrows(AppException.class,
                () -> systemSchemaController.deleteSystemSchema(schemaId));
        assertEquals(HttpStatus.METHOD_NOT_ALLOWED.value(), ex.getError().getCode());
        assertEquals("Method not allowed", ex.getError().getReason());
        assertEquals(SchemaConstants.SCHEMA_DELETE_DISABLED, ex.getError().getMessage());
        verify(schemaService, never()).deleteSystemSchema(schemaId);
    }

    @Test
    public void testDeleteSystemSchema_NotFound()
            throws ApplicationException, NotFoundException, BadRequestException {
        String schemaId = "osdu:wks:wellbore:1.0.0";
        when(featureFlag.isFeatureEnabled(SchemaConstants.SCHEMA_DELETE_FEATURE_NAME)).thenReturn(true);
        doThrow(NotFoundException.class).when(schemaService).deleteSystemSchema(schemaId);
        assertThrows(NotFoundException.class, () -> systemSchemaController.deleteSystemSchema(schemaId));
    }

    @Test
    public void testDeleteSystemSchema_BadRequest()
            throws ApplicationException, NotFoundException, BadRequestException {
        String schemaId = "osdu:wks:wellbore:1.0.0";
        when(featureFlag.isFeatureEnabled(SchemaConstants.SCHEMA_DELETE_FEATURE_NAME)).thenReturn(true);
        doThrow(BadRequestException.class).when(schemaService).deleteSystemSchema(schemaId);
        assertThrows(BadRequestException.class, () -> systemSchemaController.deleteSystemSchema(schemaId));
    }

    @Test
    public void testGetSystemSchemaReferences_SuccessScenario()
            throws ApplicationException, NotFoundException, BadRequestException {
        String schemaId = "osdu:wks:wellbore:1.0.0";
        SchemaReferencesResponse body = SchemaReferencesResponse.builder()
                .id(schemaId)
                .referencingSchemaIds(List.of("osdu:wks:well:2.0.0"))
                .build();
        when(schemaService.getSystemSchemaReferences(schemaId)).thenReturn(body);

        ResponseEntity<SchemaReferencesResponse> response =
                systemSchemaController.getSystemSchemaReferences(schemaId);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(body, response.getBody());
        verify(schemaService).getSystemSchemaReferences(schemaId);
    }

    private SchemaRequest getSchemaRequestObject() {
        return SchemaRequest.builder().schema(null).schemaInfo(SchemaInfo.builder().createdBy("creator")
                .dateCreated(new Date(System.currentTimeMillis()))
                .schemaIdentity(SchemaIdentity.builder().authority("os").entityType("well").id("os..wks.well.1.1")
                        .schemaVersionMajor(1L).schemaVersionMinor(1L).source("wks").build())
                .scope(SchemaScope.INTERNAL).status(SchemaStatus.DEVELOPMENT)
                .supersededBy(SchemaIdentity.builder().authority("os").entityType("well").id("os..wks.well.1.4")
                        .schemaVersionMajor(1L).schemaVersionMinor(1L).source("wks").build())
                .build()).build();
    }

    private SchemaInfo getSchemaInfoObject() {
        return SchemaInfo.builder().createdBy("creator").dateCreated(new Date(System.currentTimeMillis()))
                .schemaIdentity(SchemaIdentity.builder().authority("os").entityType("well").id("os..wks.well.1.1")
                        .schemaVersionMajor(1L).schemaVersionMinor(1L).source("wks").build())
                .scope(SchemaScope.INTERNAL).status(SchemaStatus.DEVELOPMENT)
                .supersededBy(SchemaIdentity.builder().authority("os").entityType("well").id("os..wks.well.1.4")
                        .schemaVersionMajor(1L).schemaVersionMinor(1L).source("wks").build())
                .build();
    }

    private SchemaUpsertResponse getSchemaUpsertResponse_Created() {
        return SchemaUpsertResponse.builder().schemaInfo(getSchemaInfoObject()).httpCode(HttpStatus.CREATED).build();
    }

    private SchemaUpsertResponse getSchemaUpsertResponse_Updated() {
        return SchemaUpsertResponse.builder().schemaInfo(getSchemaInfoObject()).httpCode(HttpStatus.OK).build();
    }
}
