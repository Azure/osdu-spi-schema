package org.opengroup.osdu.schema.service.serviceimpl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedList;
import java.util.List;

import org.json.JSONException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import static org.mockito.ArgumentMatchers.any;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.opengroup.osdu.core.common.logging.JaxRsDpsLog;
import org.opengroup.osdu.core.common.model.http.DpsHeaders;
import org.opengroup.osdu.schema.constants.SchemaConstants;
import org.opengroup.osdu.schema.enums.SchemaScope;
import org.opengroup.osdu.schema.enums.SchemaStatus;
import org.opengroup.osdu.schema.exceptions.ApplicationException;
import org.opengroup.osdu.schema.exceptions.BadRequestException;
import org.opengroup.osdu.schema.exceptions.NoSchemaFoundException;
import org.opengroup.osdu.schema.exceptions.NotFoundException;
import org.opengroup.osdu.schema.exceptions.SchemaVersionException;
import org.opengroup.osdu.schema.logging.AuditLogger;
import org.opengroup.osdu.schema.model.QueryParams;
import org.opengroup.osdu.schema.model.SchemaIdentity;
import org.opengroup.osdu.schema.model.SchemaInfo;
import org.opengroup.osdu.schema.model.SchemaReferencesResponse;
import org.opengroup.osdu.schema.model.SchemaInfoPage;
import org.opengroup.osdu.schema.model.SchemaInfoResponse;
import org.opengroup.osdu.schema.model.SchemaRequest;
import org.opengroup.osdu.schema.provider.interfaces.messagebus.IMessageBus;
import org.opengroup.osdu.schema.provider.interfaces.schemainfostore.ISchemaInfoStore;
import org.opengroup.osdu.schema.provider.interfaces.schemastore.ISchemaStore;
import org.opengroup.osdu.schema.service.IAuthorityService;
import org.opengroup.osdu.schema.service.IEntityTypeService;
import org.opengroup.osdu.schema.service.ISourceService;
import org.opengroup.osdu.schema.util.FileUtils;
import org.opengroup.osdu.schema.util.SchemaResolver;
import org.opengroup.osdu.schema.util.SchemaUtil;
import org.opengroup.osdu.schema.validation.version.SchemaMinorVersionValidator;
import org.opengroup.osdu.schema.validation.version.SchemaPatchVersionValidator;
import org.opengroup.osdu.schema.validation.version.SchemaValidationType;
import org.opengroup.osdu.schema.validation.version.SchemaVersionValidatorFactory;
import org.opengroup.osdu.schema.validation.version.VersionValidator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.DatabindException;
import tools.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
public class SchemaServiceTest {

	@InjectMocks
	SchemaService schemaService;

	@Mock
	ISchemaInfoStore schemaInfoStore;

	@Mock
	ISchemaStore schemaStore;

	@Mock
	IAuthorityService authorityService;

	@Mock
	ISourceService sourceService;

	@Mock
	IEntityTypeService entityTypeService;

	@Mock
	SchemaUtil schemaUtil;

	@Mock
	SchemaResolver schemaResolver;

	@Mock
	DpsHeaders headers;

	@Mock
	JaxRsDpsLog log;

	@Mock
	AuditLogger auditLogger;

	@Mock
	SchemaVersionValidatorFactory schemaVersionValidatorFactory;

	@Mock
	IMessageBus messageBus;

	@Mock
	SchemaMinorVersionValidator minorVersionValidator;

	@Mock
	SchemaPatchVersionValidator patchVersionValidator;

	private Date currDate = new Date();

	@BeforeEach
	public void setUp() throws ApplicationException {
		schemaService.setSchemaResolver(schemaResolver);
		when(schemaInfoStore.getSchemaInfoPage(any(), any(), anyInt())).thenCallRealMethod();
		when(schemaInfoStore.getSystemSchemaInfoPage(any(), anyInt())).thenCallRealMethod();
	}

	@Test
	public void testGetSchema_EmptySchemaId() throws BadRequestException, NotFoundException, ApplicationException {
		String schemaId = "";
		BadRequestException exception = Assertions.assertThrows(BadRequestException.class,
				() -> schemaService.getSchema(schemaId));
		assertEquals(SchemaConstants.EMPTY_ID, exception.getMessage());
	}

	@Test
	public void testGetSchema_FetchPrivateProjectTest()
			throws BadRequestException, NotFoundException, ApplicationException {
		String dataPartitionId = "private";
		when(headers.getPartitionId()).thenReturn(dataPartitionId);
		String schemaId = "os..wks..well.1.1";
		when(schemaStore.getSchema(dataPartitionId, schemaId)).thenReturn("{}");
		assertNotNull(schemaService.getSchema(schemaId));
	}

	@Test
	public void testGetSchema_FetchCommonProjectTest()
			throws BadRequestException, NotFoundException, ApplicationException {
		String dataPartitionId = "private";
		when(headers.getPartitionId()).thenReturn(dataPartitionId);
		String schemaId = "os..wks..well.1.1";
		when(schemaStore.getSchema(dataPartitionId, schemaId)).thenThrow(NotFoundException.class);
		when(schemaStore.getSystemSchema(schemaId)).thenReturn("{}");
		assertNotNull(schemaService.getSchema(schemaId));
	}

	@Test
	public void testGetSchema_NotFoundException() throws BadRequestException, NotFoundException, ApplicationException {
		String dataPartitionId = "private";
		when(headers.getPartitionId()).thenReturn(dataPartitionId);
		String schemaId = "os..wks..well.1.1";
		when(schemaStore.getSchema(dataPartitionId, schemaId)).thenThrow(NotFoundException.class);
		when(schemaStore.getSystemSchema(schemaId))
				.thenThrow(new NotFoundException(SchemaConstants.SCHEMA_NOT_PRESENT));
		NotFoundException exception = Assertions.assertThrows(NotFoundException.class,
				() -> schemaService.getSchema(schemaId));
		assertEquals(SchemaConstants.SCHEMA_NOT_PRESENT, exception.getMessage());
	}

	@Test
	public void testGetSchema_PrivateBlobWithPendingDelete_ReturnsNotFound()
			throws BadRequestException, NotFoundException, ApplicationException {
		String dataPartitionId = "private";
		when(headers.getPartitionId()).thenReturn(dataPartitionId);
		String schemaId = "os..wks..well.1.1";
		when(schemaStore.getSchema(dataPartitionId, schemaId)).thenReturn("{}");
		when(schemaInfoStore.getSchemaInfo(schemaId))
				.thenThrow(new NotFoundException(SchemaConstants.SCHEMA_NOT_PRESENT));
		when(schemaStore.getSystemSchema(schemaId))
				.thenThrow(new NotFoundException(SchemaConstants.SCHEMA_NOT_PRESENT));
		Assertions.assertThrows(NotFoundException.class, () -> schemaService.getSchema(schemaId));
	}

	@Test
	public void testGetSchema_SystemBlobWithPendingDelete_ReturnsNotFound()
			throws BadRequestException, NotFoundException, ApplicationException {
		String dataPartitionId = "private";
		when(headers.getPartitionId()).thenReturn(dataPartitionId);
		String schemaId = "os..wks..well.1.1";
		when(schemaStore.getSchema(dataPartitionId, schemaId)).thenThrow(NotFoundException.class);
		when(schemaStore.getSystemSchema(schemaId)).thenReturn("{}");
		when(schemaInfoStore.getSystemSchemaInfo(schemaId))
				.thenThrow(new NotFoundException(SchemaConstants.SCHEMA_NOT_PRESENT));
		Assertions.assertThrows(NotFoundException.class, () -> schemaService.getSchema(schemaId));
	}

	@Test
	public void testCreateSchema_withPrivateSchema()
			throws ApplicationException, NotFoundException, BadRequestException, JacksonException {
		String dataPartitionId = "tenant";
		String schemaId = "os:wks:well:1.1.1";

		SchemaRequest schReqPubInt = getMockSchemaObject_published_InternalScope();
		SchemaInfo schInfo =  getMockSchemaInfo_Published_InternalScope();

		when(schemaInfoStore.isUniqueSystemSchema(schemaId)).thenReturn(true);
		when(schemaInfoStore.isUnique(schemaId, "tenant")).thenReturn(true);
		when(headers.getPartitionId()).thenReturn(dataPartitionId);
		SchemaInfo[] schemaInfoArr = new SchemaInfo [2];
		schemaInfoArr[1]=schInfo;
		when(authorityService.checkAndRegisterAuthorityIfNotPresent(
						schReqPubInt.getSchemaInfo().getSchemaIdentity().getAuthority()))
				.thenReturn(true);
		when(sourceService.checkAndRegisterSourceIfNotPresent(
						schReqPubInt.getSchemaInfo().getSchemaIdentity().getSource()))
				.thenReturn(true);
		when(entityTypeService.checkAndRegisterEntityTypeIfNotPresent(
						schReqPubInt.getSchemaInfo().getSchemaIdentity().getEntityType()))
				.thenReturn(true);
		when(schemaResolver.resolveSchema(anyString())).thenReturn("{}");
		when(schemaStore.createSchema(anyString(), anyString())).thenReturn("{}");
		when(schemaInfoStore.createSchemaInfo(schReqPubInt)).thenReturn(schInfo);
		when(schemaStore.getSchema(anyString(), anyString())).thenReturn(schReqPubInt.getSchema().toString());

		when(schemaUtil.findSchemaToCompare(schReqPubInt.getSchemaInfo(), false)).thenReturn(schemaInfoArr);
		when(schemaVersionValidatorFactory.getVersionValidator(any(SchemaValidationType.class)))
				.thenReturn(mock(VersionValidator.class));
		assertEquals(SchemaStatus.PUBLISHED, schemaService.createSchema(schReqPubInt).getStatus());
		verify(messageBus, times(1)).publishMessage( anyString(), anyString());
	}

	@Test
	public void testCreateSchema_SuccessScenario()
			throws ApplicationException, NotFoundException, BadRequestException, JacksonException {
		when(headers.getPartitionId()).thenReturn("tenant");
		String schemaId = "os:wks:well:1.1.1";

		SchemaRequest schReq = getMockSchemaObject_published_InternalScope();
		SchemaInfo schInfo = getMockSchemaInfo_Published_InternalScope();

		when(schemaInfoStore.isUniqueSystemSchema(schemaId)).thenReturn(true);
		when(schemaInfoStore.isUnique(schemaId, "tenant")).thenReturn(true);
		SchemaInfo[] schemaInfoArr = new SchemaInfo [2];
		schemaInfoArr[1]=schInfo;
		when(authorityService.checkAndRegisterAuthorityIfNotPresent(
						schReq.getSchemaInfo().getSchemaIdentity().getAuthority()))
				.thenReturn(true);
		when(sourceService.checkAndRegisterSourceIfNotPresent(
						schReq.getSchemaInfo().getSchemaIdentity().getSource()))
				.thenReturn(true);
		when(entityTypeService.checkAndRegisterEntityTypeIfNotPresent(
						schReq.getSchemaInfo().getSchemaIdentity().getEntityType()))
				.thenReturn(true);
		when(schemaResolver.resolveSchema(anyString())).thenReturn("{}");
		when(schemaStore.createSchema(anyString(), anyString())).thenReturn("{}");
		when(schemaInfoStore.createSchemaInfo(schReq))
				.thenReturn(schInfo);
		when(schemaStore.getSchema(anyString(), anyString())).thenReturn(schReq.getSchema().toString());

		when(schemaUtil.findSchemaToCompare(schReq.getSchemaInfo(), false)).thenReturn(schemaInfoArr);
		when(schemaVersionValidatorFactory.getVersionValidator(any(SchemaValidationType.class)))
				.thenReturn(mock(VersionValidator.class));
		assertEquals(schInfo, schemaService.createSchema(schReq));
		verify(messageBus, times(1)).publishMessage( anyString(), anyString());
	}

	@Test
	public void testCreateSchema_FailScenario_CleanUpScenario()
			throws ApplicationException, NotFoundException, BadRequestException, JacksonException {
		SchemaRequest schReq = getMockSchemaObject_published_InternalScope();

		when(headers.getPartitionId()).thenReturn("tenant");
		String schemaId = "os:wks:well:1.1.1";
		when(schemaInfoStore.isUniqueSystemSchema(schemaId)).thenReturn(true);
		when(schemaInfoStore.isUnique(schemaId, "tenant")).thenReturn(true);
		SchemaInfo[] schemaInfoArr = new SchemaInfo [2];
		schemaInfoArr[1]=schReq.getSchemaInfo();
		when(authorityService.checkAndRegisterAuthorityIfNotPresent(
						schReq.getSchemaInfo().getSchemaIdentity().getAuthority()))
				.thenReturn(true);
		when(sourceService.checkAndRegisterSourceIfNotPresent(
						schReq.getSchemaInfo().getSchemaIdentity().getSource()))
				.thenReturn(true);
		when(entityTypeService.checkAndRegisterEntityTypeIfNotPresent(
						schReq.getSchemaInfo().getSchemaIdentity().getEntityType()))
				.thenReturn(true);
		when(schemaResolver.resolveSchema(anyString())).thenReturn("{}");
		when(schemaStore.createSchema(anyString(), anyString())).thenThrow(ApplicationException.class);
		when(schemaStore.getSchema(anyString(), anyString())).thenReturn(schReq.getSchema().toString());
		when(schemaUtil.findSchemaToCompare(schReq.getSchemaInfo(), false)).thenReturn(schemaInfoArr);
		when(schemaVersionValidatorFactory.getVersionValidator(any(SchemaValidationType.class)))
				.thenReturn(mock(VersionValidator.class));

		Assertions.assertThrows(ApplicationException.class, () -> schemaService.createSchema(schReq));
		verify(messageBus, times(0)).publishMessage(anyString(), anyString());
	}

	@Test
	public void testCreateSchema_SharedSchema()
			throws JacksonException, ApplicationException, BadRequestException, NotFoundException {
		String dataPartitionId = "common";

		SchemaRequest  schReqInt = getMockSchemaObject_published_InternalScope();
		SchemaRequest schReqPub = getMockSchemaObject_published();
		SchemaInfo schInfoPub = getMockSchemaInfo_Published_SharedScope();

		when(headers.getPartitionId()).thenReturn(dataPartitionId);
		when(schemaInfoStore.isUnique(anyString(), anyString())).thenReturn(true);
		SchemaInfo[] schemaInfoArr = new SchemaInfo [2];
		schemaInfoArr[1]=schInfoPub;
		when(authorityService.checkAndRegisterAuthorityIfNotPresent(
						schReqInt.getSchemaInfo().getSchemaIdentity().getAuthority()))
				.thenReturn(true);
		when(sourceService.checkAndRegisterSourceIfNotPresent(
						schReqInt.getSchemaInfo().getSchemaIdentity().getSource()))
				.thenReturn(true);
		when(entityTypeService.checkAndRegisterEntityTypeIfNotPresent(
						schReqInt.getSchemaInfo().getSchemaIdentity().getEntityType()))
				.thenReturn(true);
		when(schemaResolver.resolveSchema(anyString())).thenReturn("{}");
		when(schemaStore.createSchema(anyString(), anyString())).thenReturn("{}");
		when(schemaInfoStore.createSchemaInfo(schReqPub)).thenReturn(schInfoPub);
		when(schemaStore.getSchema(anyString(), anyString())).thenReturn(schReqPub.getSchema().toString());

		when(schemaUtil.findSchemaToCompare(schReqPub.getSchemaInfo(), false)).thenReturn(schemaInfoArr);
		when(schemaVersionValidatorFactory.getVersionValidator(any(SchemaValidationType.class)))
				.thenReturn(mock(VersionValidator.class));
		assertEquals(SchemaStatus.PUBLISHED, schemaService.createSchema(schReqPub).getStatus());
		verify(messageBus, times(1)).publishMessage( anyString(), anyString());

	}

	public void testCreateSchema_Private_SchemaAlreadyRegistered()
			throws JacksonException, ApplicationException, BadRequestException, NotFoundException {
		BadRequestException exception = Assertions.assertThrows(BadRequestException.class,
				() -> schemaService.createSchema(getMockSchemaObject_published()));
		assertEquals(SchemaConstants.SCHEMA_ID_EXISTS, exception.getMessage());
		String schemaId = getMockSchemaObject_published().getSchemaInfo().getSchemaIdentity().getId();
		String tenantId = "testing";
		when(authorityService.checkAndRegisterAuthorityIfNotPresent(
						getMockSchemaObject_published_InternalScope().getSchemaInfo().getSchemaIdentity().getAuthority()))
				.thenReturn(true);
		when(sourceService.checkAndRegisterSourceIfNotPresent(
						getMockSchemaObject_published_InternalScope().getSchemaInfo().getSchemaIdentity().getSource()))
				.thenReturn(true);
		when(entityTypeService.checkAndRegisterEntityTypeIfNotPresent(
						getMockSchemaObject_published_InternalScope().getSchemaInfo().getSchemaIdentity().getEntityType()))
				.thenReturn(true);
		when(schemaInfoStore.isUnique(schemaId, tenantId)).thenReturn(false);
		verify(messageBus, times(0)).publishMessage( anyString(), anyString());
	}

	@Test
	public void testCreateSchema_withBreakingChanges_FoundScenario()
			throws ApplicationException, NotFoundException, BadRequestException, IOException {
		when(headers.getPartitionId()).thenReturn("tenant");
		ObjectMapper mapper = new ObjectMapper();
		SchemaRequest schReqBreakingChange = getMockSchemaObject_BreakingChanges();
		SchemaInfo[] schemaInfoArr = new SchemaInfo [2];
		schemaInfoArr[1]=schReqBreakingChange.getSchemaInfo();
		String inputSchema = mapper.writeValueAsString(schReqBreakingChange.getSchema());
		String latestSchema = getMockLatestSchema_BreakingChanges();
		when(schemaStore.getSchema(anyString(), anyString())).thenReturn(latestSchema);
		when(schemaResolver.resolveSchema(anyString())).thenReturn(inputSchema);
		when(schemaUtil.findSchemaToCompare(schReqBreakingChange.getSchemaInfo(), false)).thenReturn(schemaInfoArr);
		when(schemaVersionValidatorFactory.getVersionValidator(SchemaValidationType.PATCH))
				.thenReturn(patchVersionValidator);
		doThrow(SchemaVersionException.class).when(patchVersionValidator).validateVersionChange(anyString(), anyString());
		when(schemaInfoStore.getLatestMinorVerSchema(getMockSchemaInfo_Published_InternalScope()))
				.thenReturn(latestSchema);

		Assertions.assertThrows(BadRequestException.class, () -> schemaService.createSchema(schReqBreakingChange));
		verify(messageBus, times(0)).publishMessage( anyString(), anyString());
	}

	@Test
	public void testCreateSchema_withBreakingChanges_NotFoundScenario()
			throws ApplicationException, NotFoundException, BadRequestException, IOException {
		when(headers.getPartitionId()).thenReturn("tenant");
		SchemaRequest mockSchReqPubInt = getMockSchemaObject_published_InternalScope();
		SchemaInfo mockSchInfoPubInt = getMockSchemaInfo_Published_InternalScope();
		SchemaInfo[] schemaInfoArr = new SchemaInfo [2];
		schemaInfoArr[1]=mockSchInfoPubInt;
		SchemaRequest schReqBreakingChange = getMockSchemaObject_BreakingChanges();
		ObjectMapper mapper = new ObjectMapper();
		String inputSchema = mapper.writeValueAsString(schReqBreakingChange.getSchema());
		String latestSchema = "{\"key\":\"value1\"}";
		when(schemaInfoStore.isUniqueSystemSchema("os:wks:well:1.1.1")).thenReturn(true);
		when(schemaInfoStore.isUnique("os:wks:well:1.1.1", "tenant")).thenReturn(true);
		when(schemaInfoStore.getLatestMinorVerSchema(mockSchInfoPubInt))
				.thenReturn(latestSchema);
		when(authorityService.checkAndRegisterAuthorityIfNotPresent(
						mockSchReqPubInt.getSchemaInfo().getSchemaIdentity().getAuthority()))
				.thenReturn(true);
		when(sourceService.checkAndRegisterSourceIfNotPresent(
						mockSchReqPubInt.getSchemaInfo().getSchemaIdentity().getSource()))
				.thenReturn(true);
		when(entityTypeService.checkAndRegisterEntityTypeIfNotPresent(
						mockSchReqPubInt.getSchemaInfo().getSchemaIdentity().getEntityType()))
				.thenReturn(true);
		when(schemaStore.getSchema(anyString(), anyString())).thenReturn(latestSchema);
		when(schemaResolver.resolveSchema(anyString())).thenReturn(inputSchema);
		when(schemaStore.createSchema(anyString(), anyString())).thenReturn(latestSchema);
		when(schemaInfoStore.createSchemaInfo(mockSchReqPubInt))
				.thenReturn(mockSchInfoPubInt);
		when(schemaUtil.findSchemaToCompare(mockSchReqPubInt.getSchemaInfo(), false)).thenReturn(schemaInfoArr);
		when(schemaVersionValidatorFactory.getVersionValidator(any(SchemaValidationType.class)))
				.thenReturn(mock(VersionValidator.class));
		assertEquals(mockSchInfoPubInt, schemaService.createSchema(mockSchReqPubInt));

		verify(messageBus, times(1)).publishMessage(anyString(), anyString());
	}

	@Test
	public void testCreateSchema_ApplicationException_Entity_PrivateSchema()
			throws JacksonException, ApplicationException, BadRequestException, NotFoundException {
		when(headers.getPartitionId()).thenReturn("tenant");
		when(schemaInfoStore.isUniqueSystemSchema("os:wks:well:1.1.1")).thenReturn(true);
		when(schemaInfoStore.isUnique("os:wks:well:1.1.1", "tenant")).thenReturn(true);
		SchemaRequest schReqPub = getMockSchemaObject_published();
		SchemaInfo[] schemaInfoArr = new SchemaInfo [2];
		schemaInfoArr[1]=schReqPub.getSchemaInfo();
		when(authorityService.checkAndRegisterAuthorityIfNotPresent(
				schReqPub.getSchemaInfo().getSchemaIdentity().getAuthority())).thenReturn(true);
		when(sourceService.checkAndRegisterSourceIfNotPresent(
				schReqPub.getSchemaInfo().getSchemaIdentity().getSource())).thenReturn(true);
		when(entityTypeService.checkAndRegisterEntityTypeIfNotPresent(
				schReqPub.getSchemaInfo().getSchemaIdentity().getEntityType())).thenReturn(false);
		when(schemaInfoStore.createSchemaInfo(schReqPub)).thenReturn(schReqPub.getSchemaInfo());
		when(schemaStore.getSchema(anyString(), anyString())).thenReturn("");
		when(schemaUtil.findSchemaToCompare(schReqPub.getSchemaInfo(), false)).thenReturn(schemaInfoArr);
		when(schemaVersionValidatorFactory.getVersionValidator(any(SchemaValidationType.class)))
				.thenReturn(mock(VersionValidator.class));

		ApplicationException exception = Assertions.assertThrows(ApplicationException.class,
				() -> schemaService.createSchema(schReqPub));
		assertEquals("Internal server error", exception.getMessage());
		verify(messageBus, times(0)).publishMessage( anyString(), anyString());
	}

	@Test
	public void testCreateSchema_ApplicationException_Authority_PrivateSchema()
			throws NotFoundException, BadRequestException, ApplicationException, JacksonException {
		when(headers.getPartitionId()).thenReturn("tenant");
		when(schemaInfoStore.isUniqueSystemSchema("os:wks:well:1.1.1")).thenReturn(true);
		when(schemaInfoStore.isUnique("os:wks:well:1.1.1", "tenant")).thenReturn(true);
		SchemaRequest schReqPub = getMockSchemaObject_published();
		SchemaInfo[] schemaInfoArr = new SchemaInfo [2];
		schemaInfoArr[1]=schReqPub.getSchemaInfo();
		when(authorityService.checkAndRegisterAuthorityIfNotPresent(
				schReqPub.getSchemaInfo().getSchemaIdentity().getAuthority())).thenReturn(false);
		when(sourceService.checkAndRegisterSourceIfNotPresent(
				schReqPub.getSchemaInfo().getSchemaIdentity().getSource())).thenReturn(true);
		when(entityTypeService.checkAndRegisterEntityTypeIfNotPresent(
				schReqPub.getSchemaInfo().getSchemaIdentity().getEntityType())).thenReturn(true);
		when(schemaStore.getSchema(anyString(), anyString())).thenReturn("");
		when(schemaUtil.findSchemaToCompare(schReqPub.getSchemaInfo(), false)).thenReturn(schemaInfoArr);
		when(schemaVersionValidatorFactory.getVersionValidator(any(SchemaValidationType.class)))
				.thenReturn(mock(VersionValidator.class));

		ApplicationException exception = Assertions.assertThrows(ApplicationException.class,
				() -> schemaService.createSchema(schReqPub));
		assertEquals(SchemaConstants.INTERNAL_SERVER_ERROR, exception.getMessage());
		verify(messageBus, times(0)).publishMessage( anyString(), anyString());
	}

	@Test
	public void testCreateSchema_ApplicationException_Source_PrivateSchema()
			throws JacksonException, ApplicationException, BadRequestException, NotFoundException {
		when(headers.getPartitionId()).thenReturn("tenant");
		when(schemaInfoStore.isUniqueSystemSchema("os:wks:well:1.1.1")).thenReturn(true);
		when(schemaInfoStore.isUnique("os:wks:well:1.1.1", "tenant")).thenReturn(true);
		SchemaRequest schReqPub = getMockSchemaObject_published();
		SchemaInfo[] schemaInfoArr = new SchemaInfo [2];
		schemaInfoArr[1]=schReqPub.getSchemaInfo();
		when(authorityService.checkAndRegisterAuthorityIfNotPresent(
				schReqPub.getSchemaInfo().getSchemaIdentity().getAuthority())).thenReturn(true);
		when(sourceService.checkAndRegisterSourceIfNotPresent(
				schReqPub.getSchemaInfo().getSchemaIdentity().getSource())).thenReturn(false);
		when(entityTypeService.checkAndRegisterEntityTypeIfNotPresent(
				schReqPub.getSchemaInfo().getSchemaIdentity().getEntityType())).thenReturn(true);
		when(schemaStore.getSchema(anyString(), anyString())).thenReturn("");
		when(schemaUtil.findSchemaToCompare(schReqPub.getSchemaInfo(), false)).thenReturn(schemaInfoArr);
		when(schemaVersionValidatorFactory.getVersionValidator(any(SchemaValidationType.class)))
				.thenReturn(mock(VersionValidator.class));

		ApplicationException exception = Assertions.assertThrows(ApplicationException.class,
				() -> schemaService.createSchema(schReqPub));
		assertEquals("Internal server error", exception.getMessage());
		verify(messageBus, times(0)).publishMessage( anyString(), anyString());
	}

	@Test
	public void testCreateSchema_schemaExists()
			throws ApplicationException, NotFoundException, BadRequestException, JacksonException {
		String dataPartitionId = "common";
		String schemaId = "os:wks:well:1.1.1";
		when(headers.getPartitionId()).thenReturn(dataPartitionId);
		when(schemaInfoStore.isUniqueSystemSchema(schemaId)).thenReturn(false);
		when(schemaInfoStore.isUnique(schemaId, "tenant")).thenReturn(false);

		BadRequestException exception = Assertions.assertThrows(BadRequestException.class,
				() -> schemaService.createSchema(getMockSchemaObject_published()));
		assertEquals(SchemaConstants.SCHEMA_ID_EXISTS, exception.getMessage());
		verify(messageBus, times(0)).publishMessage( anyString(), anyString());
	}

	@Test
	public void testUpdateSchema_WithPublishedState() throws ApplicationException, NotFoundException {
		when(headers.getPartitionId()).thenReturn("tenant");
		SchemaRequest schReqPub = getMockSchemaObject_published();

		when(authorityService.checkAndRegisterAuthorityIfNotPresent(
						schReqPub.getSchemaInfo().getSchemaIdentity().getAuthority()))
				.thenReturn(true);
		when(sourceService.checkAndRegisterSourceIfNotPresent(
				schReqPub.getSchemaInfo().getSchemaIdentity().getSource())).thenReturn(true);
		when(entityTypeService.checkAndRegisterEntityTypeIfNotPresent(
						schReqPub.getSchemaInfo().getSchemaIdentity().getEntityType()))
				.thenReturn(true);
		when(schemaInfoStore.getSchemaInfo("os:wks:well:1.1.1")).thenReturn(getMockSchemaInfo());

		BadRequestException exception = Assertions.assertThrows(BadRequestException.class,
				() -> schemaService.updateSchema(schReqPub));
		verify(messageBus, times(0)).publishMessage(anyString(), anyString());
		assertEquals(SchemaConstants.SCHEMA_UPDATE_EXCEPTION, exception.getMessage());
	}

	@Test
	public void testUpdateSchema_NotFoundException_Published() throws NotFoundException, ApplicationException {
		when(headers.getPartitionId()).thenReturn("tenant");
		when(schemaInfoStore.isUniqueSystemSchema("os:wks:well:1.1.1")).thenReturn(true);
		when(schemaInfoStore.isUnique("os:wks:well:1.1.1", "tenant")).thenReturn(true);
		SchemaRequest schReqPub = getMockSchemaObject_published();
		when(authorityService.checkAndRegisterAuthorityIfNotPresent(
				schReqPub.getSchemaInfo().getSchemaIdentity().getAuthority())).thenReturn(true);
		when(sourceService.checkAndRegisterSourceIfNotPresent(
				schReqPub.getSchemaInfo().getSchemaIdentity().getSource())).thenReturn(true);
		when(entityTypeService.checkAndRegisterEntityTypeIfNotPresent(
				schReqPub.getSchemaInfo().getSchemaIdentity().getEntityType())).thenReturn(true);
		when(schemaInfoStore.getSchemaInfo("os:wks:well:1.1.1")).thenThrow(NotFoundException.class);
		try {
			schemaService.updateSchema(schReqPub);
			fail("Should not succeed");

		} catch (BadRequestException e) {
			verify(messageBus, times(0)).publishMessage( anyString(), anyString());
			assertEquals(SchemaConstants.SCHEMA_PUT_CREATE_EXCEPTION, e.getMessage());
		} catch (Exception e) {
			fail("Should not get different exception");
		}
	}

	@Test
	public void testUpdateSchema_NotFoundException_Development() throws NotFoundException, ApplicationException {
		when(headers.getPartitionId()).thenReturn("tenant");
		when(schemaInfoStore.isUniqueSystemSchema("os:wks:well:1.1.1")).thenReturn(true);
		when(schemaInfoStore.isUnique("os:wks:well:1.1.1", "tenant")).thenReturn(true);
		SchemaRequest schReqPub = getMockSchemaObject_published();
		when(authorityService.checkAndRegisterAuthorityIfNotPresent(
				schReqPub.getSchemaInfo().getSchemaIdentity().getAuthority())).thenReturn(true);
		when(sourceService.checkAndRegisterSourceIfNotPresent(
				schReqPub.getSchemaInfo().getSchemaIdentity().getSource())).thenReturn(true);
		when(entityTypeService.checkAndRegisterEntityTypeIfNotPresent(
				schReqPub.getSchemaInfo().getSchemaIdentity().getEntityType())).thenReturn(true);
		when(schemaInfoStore.getSchemaInfo("os:wks:well:1.1.1")).thenThrow(NotFoundException.class);
		try {
			schemaService.updateSchema(getMockSchemaObject_Development());
			fail("Should not succeed");

		} catch (NoSchemaFoundException e) {
			verify(messageBus, times(0)).publishMessage( anyString(), anyString());
			assertEquals(SchemaConstants.INVALID_SCHEMA_UPDATE, e.getMessage());
		} catch (Exception e) {
			fail("Should not get different exception");
		}
	}

	@Test
	public void testUpdateSchema_withUnregisteredSchema() throws ApplicationException, NotFoundException {
		when(headers.getPartitionId()).thenReturn("tenant");
		when(schemaInfoStore.isUniqueSystemSchema("os:wks:well:1.1.1")).thenReturn(true);
		when(schemaInfoStore.isUnique("os:wks:well:1.1.1", "tenant")).thenReturn(true);
		SchemaRequest schReqPub = getMockSchemaObject_published();
		when(authorityService.checkAndRegisterAuthorityIfNotPresent(
						schReqPub.getSchemaInfo().getSchemaIdentity().getAuthority()))
				.thenReturn(true);
		when(sourceService.checkAndRegisterSourceIfNotPresent(
				schReqPub.getSchemaInfo().getSchemaIdentity().getSource())).thenReturn(true);
		when(entityTypeService.checkAndRegisterEntityTypeIfNotPresent(
						schReqPub.getSchemaInfo().getSchemaIdentity().getEntityType()))
				.thenReturn(true);
		when(schemaInfoStore.getSchemaInfo("os:wks:well:1.1.1")).thenThrow(NotFoundException.class);

		BadRequestException exception = Assertions.assertThrows(BadRequestException.class,
				() -> schemaService.updateSchema(schReqPub));
		verify(messageBus, times(0)).publishMessage(anyString(), anyString());
		assertEquals(SchemaConstants.SCHEMA_PUT_CREATE_EXCEPTION, exception.getMessage());
	}

	@Test
	public void testUpdateSchema_DevelopmentState() throws ApplicationException, NotFoundException, BadRequestException,
			JSONException, JacksonException {
		when(headers.getPartitionId()).thenReturn("tenant");
		SchemaInfo input = getMockSchemaInfo_development_status();
		SchemaInfo[] schemaInfoArr = new SchemaInfo [2];
		schemaInfoArr[1]=input;
		when(schemaInfoStore.getSchemaInfo("os:wks:well:1.1.1")).thenReturn(input);
		when(schemaInfoStore.updateSchemaInfo(getMockSchemaObject_Development())).thenReturn(input);

		when(schemaStore.getSchema(anyString(), anyString())).thenReturn("");
		when(schemaUtil.findSchemaToCompare(input, false)).thenReturn(schemaInfoArr);
		when(schemaVersionValidatorFactory.getVersionValidator(any(SchemaValidationType.class)))
				.thenReturn(mock(VersionValidator.class));
		assertNotNull(schemaService.updateSchema(getMockSchemaObject_Development()));
		verify(messageBus, times(1)).publishMessage( anyString(), anyString());
	}

	@Test
	public void testGetSchemaInfoList() throws ApplicationException, NotFoundException, BadRequestException {
		List<SchemaInfo> schemaInfos = new LinkedList<SchemaInfo>();
		schemaInfos.add(getMockSchemaInfo());
		QueryParams queryParams = QueryParams.builder().authority("test").limit(10).build();
		when(headers.getPartitionId()).thenReturn("test");
		when(schemaInfoStore.getSchemaInfoList(queryParams, "test")).thenReturn(schemaInfos);
		Assertions.assertEquals(1, (schemaService.getSchemaInfoList(queryParams).getSchemaInfos().size()));
	}

	@Test
	public void testGetSchemaInfoList_SharedScope()
			throws ApplicationException, NotFoundException, BadRequestException {
		List<SchemaInfo> schemaInfos = new LinkedList<SchemaInfo>();
		schemaInfos.add(getMockSchemaInfo());
		QueryParams queryParams = QueryParams.builder().scope("SHARED").authority("test").limit(10).build();
		when(schemaInfoStore.getSystemSchemaInfoList(queryParams)).thenReturn(schemaInfos);
		Assertions.assertEquals(1, (schemaService.getSchemaInfoList(queryParams).getSchemaInfos().size()));
	}

	@Test
	public void testGetSchemaInfoList_InvalidScope()
			throws ApplicationException, NotFoundException, BadRequestException {
		List<SchemaInfo> schemaInfos = new LinkedList<SchemaInfo>();
		schemaInfos.add(getMockSchemaInfo());
		QueryParams queryParams = QueryParams.builder().scope("random").authority("test").limit(10).build();
		when(schemaInfoStore.getSystemSchemaInfoList(queryParams)).thenReturn(schemaInfos);
		Assertions.assertEquals(0, (schemaService.getSchemaInfoList(queryParams).getSchemaInfos().size()));
	}

	@Test
	public void testGetSchemaInfoList_PrivateScope()
			throws ApplicationException, NotFoundException, BadRequestException {
		List<SchemaInfo> schemaInfos = new LinkedList<SchemaInfo>();
		schemaInfos.add(getMockSchemaInfo());
		QueryParams queryParams = QueryParams.builder().scope("INTERNAL").authority("test").limit(10).build();
		when(headers.getPartitionId()).thenReturn("tenant");
		when(schemaInfoStore.getSchemaInfoList(queryParams, "tenant")).thenReturn(schemaInfos);
		Assertions.assertEquals(1, (schemaService.getSchemaInfoList(queryParams).getSchemaInfos().size()));
	}

	@Test
	public void testGetSchemaInfoList_LatestVersion_MajorMinorConflict_NoLatestVersion()
			throws ApplicationException, NotFoundException, BadRequestException {

		List<SchemaInfo> schemaInt = new LinkedList<SchemaInfo>();
		List<SchemaInfo> schemaPub = new LinkedList<SchemaInfo>();
		List<SchemaInfo> schemaComb = new LinkedList<SchemaInfo>();

		schemaInt.add(getMockSchemaInfo_Published_InternalScope());
		schemaPub.add(getMockSchemaInfo());
		schemaComb.addAll(schemaPub);
		schemaComb.addAll(schemaInt);

		QueryParams queryParams = QueryParams.builder().authority("test").latestVersion(true).limit(10).build();

		when(headers.getPartitionId()).thenReturn("tenant");
		when(schemaInfoStore.getSystemSchemaInfoList(queryParams)).thenReturn(schemaPub);
		when(schemaInfoStore.getSchemaInfoList(queryParams, "tenant")).thenReturn(schemaInt);

		Assertions.assertEquals(1, (schemaService.getSchemaInfoList(queryParams).getSchemaInfos().size()));
	}

	@Test
	public void testGetSchemaInfoList_MatchingVersion_MajorGiven()
			throws ApplicationException, NotFoundException, BadRequestException {
		List<SchemaInfo> schemaInfos = new LinkedList<SchemaInfo>();
		QueryParams queryParams = QueryParams.builder().authority("test").schemaVersionMajor(1L).limit(10).build();
		when(headers.getPartitionId()).thenReturn("tenant");
		schemaInfos.add(getMockSchemaInfo());
		schemaInfos.add(getMockSchemaInfo());
		when(schemaInfoStore.getSchemaInfoList(queryParams, "tenant")).thenReturn(schemaInfos);
		when(schemaInfoStore.getSchemaInfoList(queryParams, "tenant")).thenReturn(schemaInfos);
		Assertions.assertEquals(2, (schemaService.getSchemaInfoList(queryParams).getSchemaInfos().size()));
	}

	@Test
	public void testGetSchemaInfoList_MatchingVersion_MinorGiven()
			throws ApplicationException, NotFoundException, BadRequestException {
		List<SchemaInfo> schemaInfos = new LinkedList<SchemaInfo>();
		QueryParams queryParams = QueryParams.builder().authority("test").schemaVersionMinor(1L).limit(10).build();
		when(headers.getPartitionId()).thenReturn("tenant");
		schemaInfos.add(getMockSchemaInfo());
		schemaInfos.add(getMockSchemaInfo());
		when(schemaInfoStore.getSchemaInfoList(queryParams, "tenant")).thenReturn(schemaInfos);
		when(schemaInfoStore.getSchemaInfoList(queryParams, "tenant")).thenReturn(schemaInfos);
		Assertions.assertEquals(2, (schemaService.getSchemaInfoList(queryParams).getSchemaInfos().size()));
	}

	@Test
	public void testGetSchemaInfoList_MatchingVersion_MajorMinorGiven()
			throws ApplicationException, NotFoundException, BadRequestException {
		List<SchemaInfo> schemaInfos = new LinkedList<SchemaInfo>();
		QueryParams queryParams = QueryParams.builder().authority("test").schemaVersionMajor(1L).schemaVersionMinor(1L)
				.limit(10).build();
		when(headers.getPartitionId()).thenReturn("tenant");
		schemaInfos.add(getMockSchemaInfo());
		schemaInfos.add(getMockSchemaInfo());
		when(schemaInfoStore.getSchemaInfoList(queryParams, "tenant")).thenReturn(schemaInfos);
		when(schemaInfoStore.getSchemaInfoList(queryParams, "tenant")).thenReturn(schemaInfos);
		Assertions.assertEquals(2, (schemaService.getSchemaInfoList(queryParams).getSchemaInfos().size()));
	}

	@Test
	public void testGetSchemaInfoList_MatchingVersion_PatchGiven()
			throws ApplicationException, NotFoundException, BadRequestException {
		List<SchemaInfo> schemaInfos = new LinkedList<SchemaInfo>();
		QueryParams queryParams = QueryParams.builder().authority("test").schemaVersionMinor(1L).limit(10).build();
		when(headers.getPartitionId()).thenReturn("tenant");
		schemaInfos.add(getMockSchemaInfo());
		schemaInfos.add(getMockSchemaInfo());
		when(schemaInfoStore.getSchemaInfoList(queryParams, "tenant")).thenReturn(schemaInfos);
		when(schemaInfoStore.getSchemaInfoList(queryParams, "tenant")).thenReturn(schemaInfos);
		Assertions.assertEquals(2, (schemaService.getSchemaInfoList(queryParams).getSchemaInfos().size()));
	}

	@Test
	public void testGetSchemaInfoList_LatestVersion_MajorMinorConflict_MajorVersionWithoutMinorAndPatch()
			throws ApplicationException, NotFoundException, BadRequestException {
		QueryParams queryParams = QueryParams.builder().authority("os").latestVersion(true).schemaVersionMajor(1l)
				.limit(10).build();

		List<SchemaInfo> schemaInt = new LinkedList<SchemaInfo>();
		List<SchemaInfo> schemaPub = new LinkedList<SchemaInfo>();
		List<SchemaInfo> schemaComb = new LinkedList<SchemaInfo>();

		schemaInt.add(getMockSchemaInfo_Published_InternalScope());
		schemaPub.add(getMockSchemaInfo());
		schemaComb.addAll(schemaPub);
		schemaComb.addAll(schemaInt);

		when(headers.getPartitionId()).thenReturn("tenant");

		when(schemaInfoStore.getSystemSchemaInfoList(queryParams)).thenReturn(schemaPub);
		when(schemaInfoStore.getSchemaInfoList(queryParams, "tenant")).thenReturn(schemaInt);

		Assertions.assertEquals(1, (schemaService.getSchemaInfoList(queryParams).getSchemaInfos().size()));
	}

	@Test
	public void testGetSchemaInfoList_LatestVersion_MajorMinorConflict_MinorVersionWithoutMajor()
			throws ApplicationException, NotFoundException, BadRequestException {
		QueryParams queryParams = QueryParams.builder().latestVersion(true).schemaVersionMinor(1l).limit(10).build();
		BadRequestException exception = Assertions.assertThrows(BadRequestException.class,
				() -> schemaService.getSchemaInfoList(queryParams));
		assertEquals(SchemaConstants.LATESTVERSION_MINORFILTER_WITHOUT_MAJOR, exception.getMessage());
	}

	@Test
	public void testGetSchemaInfoList_NegativeOffset() throws ApplicationException {
		QueryParams queryParams = QueryParams.builder().offset(-1).limit(10).build();
		BadRequestException exception = Assertions.assertThrows(BadRequestException.class,
				() -> schemaService.getSchemaInfoList(queryParams));
		assertEquals(SchemaConstants.INVALID_OFFSET, exception.getMessage());
	}

	@Test
	public void testGetSchemaInfoList_NegativeLimit() throws ApplicationException {
		QueryParams queryParams = QueryParams.builder().offset(0).limit(-1).build();
		BadRequestException exception = Assertions.assertThrows(BadRequestException.class,
				() -> schemaService.getSchemaInfoList(queryParams));
		assertEquals(SchemaConstants.INVALID_LIMIT, exception.getMessage());
	}

	@Test
	public void testGetSchemaInfoList_LimitAboveMaximum() throws ApplicationException {
		QueryParams queryParams = QueryParams.builder().offset(0).limit(SchemaConstants.MAX_QUERY_LIMIT + 1).build();
		BadRequestException exception = Assertions.assertThrows(BadRequestException.class,
				() -> schemaService.getSchemaInfoList(queryParams));
		assertEquals(SchemaConstants.INVALID_LIMIT_MAX, exception.getMessage());
	}

	@Test
	public void testGetSchemaInfoList_LatestVersion_MajorMinorPatch_NoLatestVersion()
			throws ApplicationException, NotFoundException, BadRequestException {
		List<SchemaInfo> schemaInfos = new LinkedList<SchemaInfo>();
		QueryParams queryParams = QueryParams.builder().authority("test").latestVersion(true).schemaVersionMajor(1L)
				.schemaVersionMinor(1L).limit(10).build();
		when(headers.getPartitionId()).thenReturn("tenant");
		when(schemaInfoStore.getSchemaInfoList(queryParams, "tenant")).thenReturn(schemaInfos);
		Assertions.assertEquals(0, (schemaService.getSchemaInfoList(queryParams).getSchemaInfos().size()));
	}

	@Test
	public void testGetSchemaInfoList_LatestVersion_WithoutScope()
			throws ApplicationException, NotFoundException, BadRequestException {

		List<SchemaInfo> schemaInt = new LinkedList<SchemaInfo>();
		List<SchemaInfo> schemaPub = new LinkedList<SchemaInfo>();
		List<SchemaInfo> schemaComb = new LinkedList<SchemaInfo>();

		schemaInt.add(getMockSchemaInfo_Published_InternalScope());
		schemaPub.add(getMockSchemaInfo());
		schemaComb.addAll(schemaPub);
		schemaComb.addAll(schemaInt);

		QueryParams queryParams = QueryParams.builder().latestVersion(true).limit(10).build();

		when(headers.getPartitionId()).thenReturn("tenant");
		when(schemaInfoStore.getSystemSchemaInfoList(queryParams)).thenReturn(schemaPub);
		when(schemaInfoStore.getSchemaInfoList(queryParams, "tenant")).thenReturn(schemaInt);

		Assertions.assertEquals(1, schemaService.getSchemaInfoList(queryParams).getSchemaInfos().size());
	}

	@Test
	public void testGetSchemaInfoList_LatestVersion_WithoutScope_ForOneAuthority()
			throws ApplicationException, NotFoundException, BadRequestException {
		List<SchemaInfo> schemaInt = new LinkedList<SchemaInfo>();
		List<SchemaInfo> schemaPub = new LinkedList<SchemaInfo>();
		List<SchemaInfo> schemaComb = new LinkedList<SchemaInfo>();

		schemaInt.add(getMockSchemaInfo_Published_InternalScope());
		schemaPub.add(getMockSchemaInfo());
		schemaComb.addAll(schemaPub);
		schemaComb.addAll(schemaInt);

		QueryParams queryParams = QueryParams.builder().authority("os").latestVersion(true).limit(10).build();

		when(headers.getPartitionId()).thenReturn("tenant");
		when(schemaInfoStore.getSystemSchemaInfoList(queryParams)).thenReturn(schemaPub);
		when(schemaInfoStore.getSchemaInfoList(queryParams, "tenant")).thenReturn(schemaInt);

		Assertions.assertEquals(1, (schemaService.getSchemaInfoList(queryParams).getSchemaInfos().size()));
	}

	@Test
	public void testGetSchemaInfoList_TestOffsetParameter_LatestVersion()
			throws ApplicationException, NotFoundException, BadRequestException {
		List<SchemaInfo> schemaInt = new LinkedList<SchemaInfo>();
		List<SchemaInfo> schemaPub = new LinkedList<SchemaInfo>();
		List<SchemaInfo> schemaComb = new LinkedList<SchemaInfo>();

		schemaInt.add(getMockSchemaInfo_Published_InternalScope());
		schemaPub.add(getMockSchemaInfo());
		schemaComb.addAll(schemaPub);
		schemaComb.addAll(schemaInt);

		QueryParams queryParams = QueryParams.builder().authority("os").latestVersion(true).limit(10).offset(1).build();

		when(headers.getPartitionId()).thenReturn("tenant");
		when(schemaInfoStore.getSchemaInfoList(queryParams, "common")).thenReturn(schemaPub);
		when(schemaInfoStore.getSchemaInfoList(queryParams, "tenant")).thenReturn(schemaInt);

		Assertions.assertEquals(0, (schemaService.getSchemaInfoList(queryParams).getSchemaInfos().size()));
	}

	@Test
	public void testGetSchemaInfoList_TestOffsetParameter()
			throws ApplicationException, NotFoundException, BadRequestException {
		List<SchemaInfo> schemaInt = new LinkedList<SchemaInfo>();
		List<SchemaInfo> schemaPub = new LinkedList<SchemaInfo>();
		List<SchemaInfo> schemaComb = new LinkedList<SchemaInfo>();

		schemaInt.add(getMockSchemaInfo_INTERNAL_EntityWellBore());
		schemaPub.add(getMockSchemaInfo());
		schemaComb.addAll(schemaPub);
		schemaComb.addAll(schemaInt);

		QueryParams queryParams = QueryParams.builder().authority("os").limit(10).offset(1).build();

		when(headers.getPartitionId()).thenReturn("tenant");
		when(schemaInfoStore.getSystemSchemaInfoList(queryParams)).thenReturn(schemaPub);
		when(schemaInfoStore.getSchemaInfoList(queryParams, "tenant")).thenReturn(schemaInt);

		List<SchemaInfo> result = schemaService.getSchemaInfoList(queryParams).getSchemaInfos();

		Assertions.assertEquals(1, (result.size()));
		Assertions.assertEquals("os:abc:well:1.1.1", (result.get(0).getSchemaIdentity().getId()));
	}

	@Test
	public void testGetSchemaInfoList_UsesStorePageCountsForTotalCount()
			throws ApplicationException, BadRequestException {
		QueryParams queryParams = QueryParams.builder().authority("os").limit(10).offset(1).build();
		List<SchemaInfo> schemaPub = new LinkedList<>(List.of(getMockSchemaInfo()));
		List<SchemaInfo> schemaInt = new LinkedList<>(List.of(getMockSchemaInfo_INTERNAL_EntityWellBore()));

		when(headers.getPartitionId()).thenReturn("tenant");
		doReturn(new SchemaInfoPage(schemaPub, 500))
				.when(schemaInfoStore).getSystemSchemaInfoPage(queryParams, 11);
		doReturn(new SchemaInfoPage(schemaInt, 300))
				.when(schemaInfoStore).getSchemaInfoPage(queryParams, "tenant", 11);

		SchemaInfoResponse response = schemaService.getSchemaInfoList(queryParams);

		Assertions.assertEquals(800, response.getTotalCount());
		Assertions.assertEquals(1, response.getCount());
		Assertions.assertEquals("os:abc:well:1.1.1", response.getSchemaInfos().get(0).getSchemaIdentity().getId());
		verify(schemaInfoStore, never()).getSystemSchemaInfoList(any());
		verify(schemaInfoStore, never()).getSchemaInfoList(any(), any());
	}

	@Test
	public void testGetSchemaInfoList_SharedScope_QueriesOnlySystemPage()
			throws ApplicationException, BadRequestException {
		QueryParams queryParams = QueryParams.builder().scope("SHARED").limit(5).build();

		doReturn(new SchemaInfoPage(new LinkedList<>(List.of(getMockSchemaInfo())), 42))
				.when(schemaInfoStore).getSystemSchemaInfoPage(queryParams, 5);

		SchemaInfoResponse response = schemaService.getSchemaInfoList(queryParams);

		Assertions.assertEquals(42, response.getTotalCount());
		Assertions.assertEquals(1, response.getCount());
		verify(schemaInfoStore, never()).getSchemaInfoPage(any(), any(), anyInt());
	}

	@Test
	public void testGetSchemaInfoList_InternalScope_QueriesOnlyTenantPage()
			throws ApplicationException, BadRequestException {
		QueryParams queryParams = QueryParams.builder().scope("INTERNAL").limit(5).offset(3).build();

		when(headers.getPartitionId()).thenReturn("tenant");
		doReturn(new SchemaInfoPage(new LinkedList<>(), 3))
				.when(schemaInfoStore).getSchemaInfoPage(queryParams, "tenant", 8);

		SchemaInfoResponse response = schemaService.getSchemaInfoList(queryParams);

		Assertions.assertEquals(3, response.getTotalCount());
		Assertions.assertEquals(0, response.getCount());
		verify(schemaInfoStore, never()).getSystemSchemaInfoPage(any(), anyInt());
	}

	@Test
	public void testGetSchemaInfoList_LatestVersion_DoesNotUseStorePages()
			throws ApplicationException, BadRequestException {
		QueryParams queryParams = QueryParams.builder().authority("os").latestVersion(true).limit(10).build();

		when(headers.getPartitionId()).thenReturn("tenant");
		when(schemaInfoStore.getSystemSchemaInfoList(queryParams))
				.thenReturn(new LinkedList<>(List.of(getMockSchemaInfo())));
		when(schemaInfoStore.getSchemaInfoList(queryParams, "tenant"))
				.thenReturn(new LinkedList<>(List.of(getMockSchemaInfo_Published_InternalScope())));

		SchemaInfoResponse response = schemaService.getSchemaInfoList(queryParams);

		Assertions.assertEquals(response.getSchemaInfos().size(), response.getTotalCount());
		verify(schemaInfoStore, never()).getSystemSchemaInfoPage(any(), anyInt());
		verify(schemaInfoStore, never()).getSchemaInfoPage(any(), any(), anyInt());
	}

	@Test
	public void testGetSchemaInfoList_LatestVersion_WithScopeInternal_WithoutAuthority()
			throws ApplicationException, NotFoundException, BadRequestException {
		List<SchemaInfo> schemaInfos = new LinkedList<SchemaInfo>();
		QueryParams queryParams = QueryParams.builder().latestVersion(true).scope("INTERNAL").limit(10).build();

		schemaInfos.add(getMockSchemaInfo_INTERNAL_EntityWellBore());
		schemaInfos.add(getMockSchemaInfo_Published_InternalScope());

		when(headers.getPartitionId()).thenReturn("tenant");
		when(schemaInfoStore.getSchemaInfoList(queryParams, "tenant")).thenReturn(schemaInfos.subList(0, 1));

		Assertions.assertTrue(schemaService.getSchemaInfoList(queryParams).getSchemaInfos().size() > 0);

		for(SchemaInfo outputSchemaInfo : schemaService.getSchemaInfoList(queryParams).getSchemaInfos()) {
			Assertions.assertTrue("INTERNAL".equals(outputSchemaInfo.getScope().toString()));
		}

	}

	@Test
	public void testGetSchemaInfoList_LatestVersion_WithScopeInternal_WithOneAuthority()
			throws ApplicationException, NotFoundException, BadRequestException {
		List<SchemaInfo> schemaInfos = new LinkedList<SchemaInfo>();
		QueryParams queryParams = QueryParams.builder().authority("os").latestVersion(true).scope("INTERNAL").limit(10).build();
		schemaInfos.add(getMockSchemaInfo_Published_InternalScope());

		when(headers.getPartitionId()).thenReturn("tenant");
		when(schemaInfoStore.getSchemaInfoList(queryParams, "tenant")).thenReturn(schemaInfos);

		Assertions.assertEquals(1, (schemaService.getSchemaInfoList(queryParams).getSchemaInfos().size()));
		Assertions.assertTrue("INTERNAL".equals(schemaService.getSchemaInfoList(queryParams).getSchemaInfos().get(0).getScope().toString()));
	}

	@Test
	public void testGetSchemaInfoList_LatestVersion_WithScopeShared_WithoutAuthority()
			throws ApplicationException, NotFoundException, BadRequestException {
		List<SchemaInfo> schemaInfos = new LinkedList<SchemaInfo>();
		QueryParams queryParams = QueryParams.builder().latestVersion(true).scope("SHARED").limit(10).build();
		schemaInfos.add(getMockSchemaInfo_Published_SharedScope());
		schemaInfos.add(getMockSchemaInfo_SHARED_EntityWellBore());

		when(headers.getPartitionId()).thenReturn("tenant");
		when(schemaInfoStore.getSystemSchemaInfoList(queryParams)).thenReturn(schemaInfos);

		List<SchemaInfo> finalList = schemaService.getSchemaInfoList(queryParams).getSchemaInfos();

		Assertions.assertTrue(finalList.size() == 2);

		for(SchemaInfo outputSchemaInfo : finalList) {
			Assertions.assertTrue("SHARED".equals(outputSchemaInfo.getScope().toString()));
		}

	}

	@Test
	public void testGetSchemaInfoList_LatestVersion_WithScopeShared_WithOneAuthority()
			throws ApplicationException, NotFoundException, BadRequestException {

		List<SchemaInfo> schemaInfos = new LinkedList<SchemaInfo>();
		QueryParams queryParams = QueryParams.builder().authority("os").latestVersion(true).scope("SHARED").limit(10).build();
		schemaInfos.add(getMockSchemaInfo_Published_SharedScope());

		when(headers.getPartitionId()).thenReturn("tenant");
		when(schemaInfoStore.getSystemSchemaInfoList(queryParams)).thenReturn(schemaInfos);

		Assertions.assertEquals(1, (schemaService.getSchemaInfoList(queryParams).getSchemaInfos().size()));
		Assertions.assertTrue("SHARED".equals(schemaService.getSchemaInfoList(queryParams).getSchemaInfos().get(0).getScope().toString()));
		Assertions.assertTrue("os".equals(schemaService.getSchemaInfoList(queryParams).getSchemaInfos().get(0).getSchemaIdentity().getAuthority()));


	}

	@Test
	public void testGetSchemaInfoList_LatestVersion_MajorMinorPatchConflict_PatchVersionWithoutMinor()
			throws ApplicationException, NotFoundException, BadRequestException {
		QueryParams queryParams = QueryParams.builder().authority("test").latestVersion(true).schemaVersionMajor(1L)
				.schemaVersionPatch(1L).limit(10).build();
		BadRequestException exception = Assertions.assertThrows(BadRequestException.class,
				() -> schemaService.getSchemaInfoList(queryParams));
		assertEquals(SchemaConstants.LATESTVERSION_PATCHFILTER_WITHOUT_MINOR, exception.getMessage());
	}

	@Test
	public void testGetSchemaInfoList_LatestVersion_MajorMinorConflict_PatchVersionWithoutMajor()
			throws ApplicationException, NotFoundException, BadRequestException {
		QueryParams queryParams = QueryParams.builder().latestVersion(true).schemaVersionMinor(1l)
				.schemaVersionPatch(1L).limit(10).build();
		BadRequestException exception = Assertions.assertThrows(BadRequestException.class,
				() -> schemaService.getSchemaInfoList(queryParams));
		assertEquals(SchemaConstants.LATESTVERSION_MINORFILTER_WITHOUT_MAJOR, exception.getMessage());
	}

	@Test
	public void testUpsertSchema_SuccessfullUpdate()
			throws ApplicationException, NotFoundException, BadRequestException, DatabindException, JacksonException {

		SchemaInfo schInfo = getMockSchemaInfo_development_status();
		SchemaRequest schReq = getMockSchemaObject_Development();
		SchemaInfo[] schemaInfoArr = new SchemaInfo [2];
		schemaInfoArr[1]=schInfo;
		when(headers.getPartitionId()).thenReturn("tenant");
		when(schemaInfoStore.getSchemaInfo("os:wks:well:1.1.1")).thenReturn(schInfo);
		when(schemaInfoStore.updateSchemaInfo(schReq)).thenReturn(schInfo);
		when(schemaStore.createSchema(anyString(), anyString())).thenReturn("{}");
		when(schemaStore.getSchema(anyString(), anyString())).thenReturn("");

		when(schemaUtil.findSchemaToCompare(schInfo, false)).thenReturn(schemaInfoArr);
		when(schemaVersionValidatorFactory.getVersionValidator(any(SchemaValidationType.class)))
				.thenReturn(mock(VersionValidator.class));

		assertEquals(HttpStatus.OK, schemaService.upsertSchema(schReq).getHttpCode());
	}

	@Test
	public void testUpsertSchema_SuccessfullCreate()
			throws ApplicationException, NotFoundException, BadRequestException, DatabindException, JacksonException {

		//throw exception while updating the schema
		SchemaRequest schReq = getMockSchemaObject_Development();
		SchemaInfo schInfoCr = getMockSchemaInfo_development_status();
		SchemaInfo[] schemaInfoArr = new SchemaInfo [2];
		schemaInfoArr[1]=schReq.getSchemaInfo();
		when(headers.getPartitionId()).thenReturn("tenant");
		when(schemaInfoStore.getSchemaInfo("os:wks:well:1.1.1")).thenThrow(new NotFoundException())
				.thenReturn(schInfoCr);  // compare step reads existing metadata



		//Create schema call
		when(headers.getPartitionId()).thenReturn("tenant");
		String schemaId = "os:wks:well:1.1.1";

		when(schemaInfoStore.isUniqueSystemSchema(schemaId)).thenReturn(true);
		when(schemaInfoStore.isUnique(schemaId, "tenant")).thenReturn(true);
		when(authorityService.checkAndRegisterAuthorityIfNotPresent(
						schReq.getSchemaInfo().getSchemaIdentity().getAuthority()))
				.thenReturn(true);
		when(sourceService.checkAndRegisterSourceIfNotPresent(
						schReq.getSchemaInfo().getSchemaIdentity().getSource()))
				.thenReturn(true);
		when(entityTypeService.checkAndRegisterEntityTypeIfNotPresent(
						schReq.getSchemaInfo().getSchemaIdentity().getEntityType()))
				.thenReturn(true);
		when(schemaResolver.resolveSchema(anyString())).thenReturn("{}");
		when(schemaStore.createSchema(anyString(), anyString())).thenReturn("{}");
		when(schemaInfoStore.createSchemaInfo(schReq))
				.thenReturn(schInfoCr);
		when(schemaStore.getSchema(anyString(), anyString())).thenReturn("");

		when(schemaUtil.findSchemaToCompare(schReq.getSchemaInfo(), false)).thenReturn(schemaInfoArr);

		when(schemaVersionValidatorFactory.getVersionValidator(any(SchemaValidationType.class)))
				.thenReturn(mock(VersionValidator.class));
		assertEquals(HttpStatus.CREATED, schemaService.upsertSchema(schReq).getHttpCode());
	}

	@Test
	public void testUpsertSchema_WhenSchemaExistInOtherTenant()
			throws ApplicationException, NotFoundException, BadRequestException {
		//schemaInfoStore.isUnique(schemaId, dataPartitionId)


		//throw exception while updating the schema
		SchemaRequest schReq = getMockSchemaObject_Development();

		when(headers.getPartitionId()).thenReturn("tenant");
		when(schemaInfoStore.getSchemaInfo("os:wks:well:1.1.1")).thenThrow(new NotFoundException());

		//Create schema call
		when(headers.getPartitionId()).thenReturn("tenant");
		String schemaId = "os:wks:well:1.1.1";

		when(schemaInfoStore.isUnique(schemaId, "tenant")).thenReturn(false);
		Assertions.assertThrows(BadRequestException.class, () -> schemaService.upsertSchema(schReq).getHttpCode());
	}

	@Test
	public void testSchemaCreate_Patch_BreakingChanges()
			throws ApplicationException, NotFoundException, BadRequestException, DatabindException, JacksonException {
		SchemaRequest schReq = getMockSchemaObject_Development();
		SchemaInfo[] schemaInfoArr = new SchemaInfo [2];
		schemaInfoArr[1]=schReq.getSchemaInfo();
		when(schemaInfoStore.isUnique(anyString(), anyString())).thenReturn(true);
		when(schemaUtil.findSchemaToCompare(schReq.getSchemaInfo(), false)).thenReturn(schemaInfoArr);
		when(schemaResolver.resolveSchema(anyString())).thenReturn("{}");
		when(schemaStore.getSchema(anyString(), anyString())).thenReturn("{}");
		when(schemaVersionValidatorFactory.getVersionValidator(SchemaValidationType.PATCH))
				.thenReturn(patchVersionValidator);
		doThrow(new SchemaVersionException(SchemaConstants.BREAKING_CHANGES_PATCH)).when(patchVersionValidator).validateVersionChange(anyString(), anyString());
		when(headers.getPartitionId()).thenReturn("tenant");

		Assertions.assertThrows(BadRequestException.class, () -> schemaService.createSchema(schReq));
		verify(schemaStore, times(0)).createSchema(anyString(), anyString());
	}

	@Test
	public void testSchemaCreate_WhenMajorVersionIsGreater_BreakingChanges()
			throws ApplicationException, NotFoundException, BadRequestException, DatabindException, JacksonException {
		SchemaRequest schReq = getMockSchemaObject_Development();

		SchemaInfo latestFoundInSystem = SchemaInfo.builder()
				.schemaIdentity(SchemaIdentity.builder().authority("os").source("wks").entityType("well")
						.schemaVersionMajor(1L).schemaVersionMinor(2L).schemaVersionPatch(1L)
						.id("os:wks:well:1.2.1").build())
				.dateCreated(currDate).scope(SchemaScope.INTERNAL).status(SchemaStatus.DEVELOPMENT).build();

		SchemaInfo[] schemaInfoArr = new SchemaInfo [2];
		schemaInfoArr[1]=latestFoundInSystem;
		when(schemaInfoStore.isUnique(anyString(), anyString())).thenReturn(true);
		when(schemaUtil.findSchemaToCompare(schReq.getSchemaInfo(), false)).thenReturn(schemaInfoArr);
		when(schemaResolver.resolveSchema(anyString())).thenReturn("{}");
		when(schemaStore.getSchema(anyString(), anyString())).thenReturn("{}");
		when(schemaVersionValidatorFactory.getVersionValidator(SchemaValidationType.MINOR))
				.thenReturn(minorVersionValidator);
		doThrow(new SchemaVersionException(SchemaConstants.BREAKING_CHANGES_MINOR)).when(minorVersionValidator).validateVersionChange(anyString(), anyString());
		when(headers.getPartitionId()).thenReturn("tenant");

		Assertions.assertThrows(BadRequestException.class, () -> schemaService.createSchema(schReq));
		verify(schemaStore, times(0)).createSchema(anyString(), anyString());
	}

	@Test
	public void testSchemaCreate_WhenMajorVersionIsLesser_BreakingChanges()
			throws ApplicationException, NotFoundException, BadRequestException, DatabindException, JacksonException {
		SchemaRequest schReq = getMockSchemaObject_Development();

		SchemaInfo latestFoundInSystem = SchemaInfo.builder()
				.schemaIdentity(SchemaIdentity.builder().authority("os").source("wks").entityType("well")
						.schemaVersionMajor(1L).schemaVersionMinor(0L).schemaVersionPatch(1L)
						.id("os:wks:well:1.0.1").build())
				.dateCreated(currDate).scope(SchemaScope.INTERNAL).status(SchemaStatus.DEVELOPMENT).build();

		SchemaInfo[] schemaInfoArr = new SchemaInfo [2];
		schemaInfoArr[1]=latestFoundInSystem;
		when(schemaInfoStore.isUnique(anyString(), anyString())).thenReturn(true);
		when(schemaUtil.findSchemaToCompare(schReq.getSchemaInfo(), false)).thenReturn(schemaInfoArr);
		when(schemaResolver.resolveSchema(anyString())).thenReturn("{}");
		when(schemaStore.getSchema(anyString(), anyString())).thenReturn("{}");
		when(schemaVersionValidatorFactory.getVersionValidator(SchemaValidationType.MINOR))
				.thenReturn(minorVersionValidator);
		doThrow(new SchemaVersionException(SchemaConstants.BREAKING_CHANGES_MINOR)).when(minorVersionValidator).validateVersionChange(anyString(), anyString());
		when(headers.getPartitionId()).thenReturn("tenant");

		Assertions.assertThrows(BadRequestException.class, () -> schemaService.createSchema(schReq));
		verify(schemaStore, times(0)).createSchema(anyString(), anyString());
	}

	@Test
	public void testUpsertSchema_Badrequest()
			throws ApplicationException, NotFoundException, BadRequestException {
		//schemaInfoStore.isUnique(schemaId, dataPartitionId)


		//throw exception while updating the schema
		SchemaRequest schReq = getMockSchemaObject_Development();

		when(headers.getPartitionId()).thenReturn("tenant");
		when(schemaInfoStore.getSchemaInfo("os:wks:well:1.1.1")).thenThrow(new NotFoundException());

		//Create schema call
		when(headers.getPartitionId()).thenReturn("tenant");
		String schemaId = "os:wks:well:1.1.1";

		when(schemaInfoStore.isUnique(schemaId, "tenant")).thenReturn(false);

		try {
			schemaService.upsertSchema(schReq).getHttpCode();
		}catch (BadRequestException badreqEx) {
			assertTrue(SchemaConstants.INVALID_UPDATE_OPERATION.equals(badreqEx.getMessage()));
		}

	}

	private SchemaRequest getMockSchemaObject_published() {
		return SchemaRequest.builder().schema("{}")
				.schemaInfo(SchemaInfo.builder()
						.schemaIdentity(SchemaIdentity.builder().authority("os").source("wks").entityType("well")
								.schemaVersionMajor(1L).schemaVersionMinor(1L).schemaVersionPatch(1L)
								.id("os:wks:well:1.1.1").build())
						.dateCreated(currDate).scope(SchemaScope.SHARED).status(SchemaStatus.PUBLISHED).build())
				.build();

	}

	private SchemaRequest getMockSchemaObject_published_InternalScope() {
		return SchemaRequest.builder().schema("{}")
				.schemaInfo(SchemaInfo.builder()
						.schemaIdentity(SchemaIdentity.builder().authority("os").source("wks").entityType("well")
								.schemaVersionMajor(1L).schemaVersionMinor(1L).schemaVersionPatch(1L)
								.id("os:wks:well:1.1.1").build())
						.dateCreated(currDate).scope(SchemaScope.INTERNAL).status(SchemaStatus.PUBLISHED).build())
				.build();

	}

	private SchemaRequest getMockSchemaObject_published_SharedScope() {
		return SchemaRequest.builder().schema("{}")
				.schemaInfo(SchemaInfo.builder()
						.schemaIdentity(SchemaIdentity.builder().authority("os").source("wks").entityType("well")
								.schemaVersionMajor(1L).schemaVersionMinor(1L).schemaVersionPatch(1L)
								.id("os:wks:well:1.1.1").build())
						.dateCreated(currDate).scope(SchemaScope.SHARED).status(SchemaStatus.PUBLISHED).build())
				.build();

	}

	private SchemaRequest getMockSchemaObject_BreakingChanges() throws IOException {

		String schema = new FileUtils().read("/schema_compare/original-schema.json");
		return SchemaRequest.builder().schema(schema)
				.schemaInfo(SchemaInfo.builder()
						.schemaIdentity(SchemaIdentity.builder().authority("os").source("wks").entityType("well")
								.schemaVersionMajor(1L).schemaVersionMinor(1L).schemaVersionPatch(1L)
								.id("os:wks:well:1.1.1").build())
						.dateCreated(currDate).scope(SchemaScope.INTERNAL).status(SchemaStatus.PUBLISHED).build())
				.build();

	}

	private String getMockLatestSchema_BreakingChanges() throws IOException {

		String schema = new FileUtils().read("/schema_compare/schema-with-reqprop-extraelement.json");
		return schema;
	}

	private SchemaRequest getMockSchemaObject_Development() {
		return SchemaRequest.builder().schema("{}")
				.schemaInfo(SchemaInfo.builder()
						.schemaIdentity(SchemaIdentity.builder().authority("os").source("wks").entityType("well")
								.schemaVersionMajor(1L).schemaVersionMinor(1L).schemaVersionPatch(1L)
								.id("os:wks:well:1.1.1").build())
						.dateCreated(currDate).scope(SchemaScope.INTERNAL).status(SchemaStatus.DEVELOPMENT).build())
				.build();

	}

	private SchemaInfo getMockSchemaInfo() {
		return SchemaInfo.builder()
				.schemaIdentity(
						SchemaIdentity.builder().authority("os").source("wks").entityType("well").schemaVersionMajor(1L)
								.schemaVersionMinor(1L).schemaVersionPatch(1L).id("os:wks:well:1.1.1").build())
				.dateCreated(currDate).scope(SchemaScope.SHARED).status(SchemaStatus.PUBLISHED).build();

	}

	private SchemaInfo getMockSchemaInfo_SHARED_EntityWellBore() {
		return SchemaInfo.builder()
				.schemaIdentity(
						SchemaIdentity.builder().authority("os").source("abc").entityType("wellbore").schemaVersionMajor(1L)
								.schemaVersionMinor(1L).schemaVersionPatch(1L).id("os:wks:well:1.1.1").build())
				.dateCreated(currDate).scope(SchemaScope.SHARED).status(SchemaStatus.PUBLISHED).build();

	}

	private SchemaInfo getMockSchemaInfo_INTERNAL_EntityWellBore() {
		return SchemaInfo.builder()
				.schemaIdentity(
						SchemaIdentity.builder().authority("os").source("abc").entityType("wellbore").schemaVersionMajor(1L)
								.schemaVersionMinor(1L).schemaVersionPatch(1L).id("os:abc:well:1.1.1").build())
				.dateCreated(currDate).scope(SchemaScope.INTERNAL).status(SchemaStatus.PUBLISHED).build();

	}

	private SchemaInfo getMockSchemaInfo_Published_InternalScope() {
		return SchemaInfo.builder()
				.schemaIdentity(
						SchemaIdentity.builder().authority("os").source("wks").entityType("well").schemaVersionMajor(1L)
								.schemaVersionMinor(1L).schemaVersionPatch(1L).id("os:wks:well:1.1.1").build())
				.dateCreated(currDate).scope(SchemaScope.INTERNAL).status(SchemaStatus.PUBLISHED).build();
	}

	private SchemaInfo getMockSchemaInfo_Published_SharedScope() {
		return SchemaInfo.builder()
				.schemaIdentity(
						SchemaIdentity.builder().authority("os").source("wks").entityType("well").schemaVersionMajor(1L)
								.schemaVersionMinor(1L).schemaVersionPatch(1L).id("os:wks:well:1.1.1").build())
				.dateCreated(currDate).scope(SchemaScope.SHARED).status(SchemaStatus.PUBLISHED).build();
	}

	private SchemaInfo getMockSchemaInfo_development_status() {
		return SchemaInfo.builder()
				.schemaIdentity(
						SchemaIdentity.builder().authority("os").source("wks").entityType("well").schemaVersionMajor(1L)
								.schemaVersionMinor(1L).schemaVersionPatch(1L).id("os:wks:well:1.1.1").build())
				.dateCreated(currDate).scope(SchemaScope.INTERNAL).status(SchemaStatus.DEVELOPMENT).build();

	}

	private void stubPendingDelete(String schemaId, boolean system) throws ApplicationException {
		when(schemaInfoStore.completePendingDelete(
				eq(schemaId), eq(system), any(ISchemaInfoStore.DeleteCleanup.class)))
				.thenAnswer(invocation -> {
					invocation.getArgument(2, ISchemaInfoStore.DeleteCleanup.class).run();
					return true;
				});
	}

	@Test
	public void testDeleteSchema_SuccessScenario() throws BadRequestException, NotFoundException, ApplicationException {
		String schemaId = "os:wks:well:1.1.1";
		SchemaInfo schemaInfo = getMockSchemaInfo_development_status();
		when(headers.getPartitionId()).thenReturn("tenant1");
		when(schemaInfoStore.getSchemaInfo(schemaId)).thenReturn(schemaInfo);
		when(schemaInfoStore.findSchemaIdsReferencing(schemaId)).thenReturn(Collections.emptyList());
		when(schemaInfoStore.markDevelopmentSchemaForDeletion(schemaId)).thenReturn(true);
		stubPendingDelete(schemaId, false);
		when(schemaStore.cleanSchemaProject(schemaId)).thenReturn(true);

		schemaService.deleteSchema(schemaId);

		InOrder cleanupOrder = inOrder(schemaInfoStore, schemaStore);
		cleanupOrder.verify(schemaInfoStore).markDevelopmentSchemaForDeletion(schemaId);
		cleanupOrder.verify(schemaStore).cleanSchemaProject(schemaId);
		verify(messageBus, times(1)).publishMessage(schemaId, SchemaConstants.SCHEMA_DELETE_EVENT_TYPE);
		verify(auditLogger, times(1)).schemaDeletedSuccess(Collections.singletonList(schemaId));
		verify(log, atLeastOnce()).debug(contains("Schema DELETE $ref check started"));
		verify(log, atLeastOnce()).debug(contains("Schema DELETE $ref check clear"));
	}

	@Test
	public void testDeleteSchema_BlockedWhenReferencedByRawRef()
			throws BadRequestException, NotFoundException, ApplicationException {
		String schemaId = "os:wks:well:1.1.1";
		String dependentId = "os:wks:wellbore:2.0.0";
		SchemaInfo target = getMockSchemaInfo_development_status();
		when(headers.getPartitionId()).thenReturn("tenant1");
		when(schemaInfoStore.getSchemaInfo(schemaId)).thenReturn(target);
		when(schemaInfoStore.findSchemaIdsReferencing(schemaId))
				.thenReturn(List.of(dependentId));

		BadRequestException ex = Assertions.assertThrows(BadRequestException.class,
				() -> schemaService.deleteSchema(schemaId));
		assertTrue(ex.getMessage().contains(dependentId));
		assertTrue(ex.getMessage().contains(schemaId));

		verify(schemaInfoStore, times(0)).markDevelopmentSchemaForDeletion(anyString());
		verify(schemaStore, times(0)).cleanSchemaProject(anyString());
		verify(messageBus, times(0)).publishMessage(anyString(), anyString());
		verify(auditLogger, times(1)).schemaDeletedFailure(Collections.singletonList(schemaId));
		verify(log, atLeastOnce()).debug(contains("Schema DELETE $ref check started"));
		verify(log, atLeastOnce()).warning(contains("Schema DELETE $ref check blocked"));
	}

	@Test
	public void testDeleteSchema_BlockedWhenReferencedByResolvedDefinitionsForm()
			throws BadRequestException, NotFoundException, ApplicationException {
		String schemaId = "os:wks:well:1.1.1";
		String dependentId = "os:wks:wellbore:2.0.0";
		SchemaInfo target = getMockSchemaInfo_development_status();
		when(headers.getPartitionId()).thenReturn("tenant1");
		when(schemaInfoStore.getSchemaInfo(schemaId)).thenReturn(target);
		when(schemaInfoStore.findSchemaIdsReferencing(schemaId))
				.thenReturn(List.of(dependentId));

		BadRequestException ex = Assertions.assertThrows(BadRequestException.class,
				() -> schemaService.deleteSchema(schemaId));
		assertTrue(ex.getMessage().contains(dependentId));

		verify(schemaInfoStore, times(0)).markDevelopmentSchemaForDeletion(anyString());
		verify(messageBus, times(0)).publishMessage(anyString(), anyString());
	}

	@Test
	public void testDeleteSchema_AllowedWhenOtherSchemasDoNotReference()
			throws BadRequestException, NotFoundException, ApplicationException {
		String schemaId = "os:wks:well:1.1.1";
		SchemaInfo target = getMockSchemaInfo_development_status();
		when(headers.getPartitionId()).thenReturn("tenant1");
		when(schemaInfoStore.getSchemaInfo(schemaId)).thenReturn(target);
		when(schemaInfoStore.findSchemaIdsReferencing(schemaId)).thenReturn(Collections.emptyList());
		when(schemaInfoStore.markDevelopmentSchemaForDeletion(schemaId)).thenReturn(true);
		stubPendingDelete(schemaId, false);
		when(schemaStore.cleanSchemaProject(schemaId)).thenReturn(true);

		schemaService.deleteSchema(schemaId);

		verify(schemaInfoStore, times(1)).markDevelopmentSchemaForDeletion(schemaId);
		verify(messageBus, times(1)).publishMessage(schemaId, SchemaConstants.SCHEMA_DELETE_EVENT_TYPE);
		verify(auditLogger, times(1)).schemaDeletedSuccess(Collections.singletonList(schemaId));
	}

	@Test
	public void testDeleteSchema_PublishedStatusRejected() throws ApplicationException, NotFoundException {
		String schemaId = "os:wks:well:1.1.1";
		SchemaInfo schemaInfo = getMockSchemaInfo_Published_InternalScope();
		when(schemaInfoStore.getSchemaInfo(schemaId)).thenReturn(schemaInfo);

		Assertions.assertThrows(BadRequestException.class, () -> schemaService.deleteSchema(schemaId));

		verify(schemaInfoStore, times(0)).markDevelopmentSchemaForDeletion(anyString());
		verify(schemaStore, times(0)).cleanSchemaProject(anyString());
		verify(messageBus, times(0)).publishMessage(anyString(), anyString());
		verify(auditLogger, times(1)).schemaDeletedFailure(Collections.singletonList(schemaId));
	}

	@Test
	public void testDeleteSchema_SharedScopeRejected() throws ApplicationException, NotFoundException {
		String schemaId = "os:wks:well:1.1.1";
		SchemaInfo schemaInfo = getMockSchemaInfo_Published_SharedScope();
		schemaInfo.setStatus(SchemaStatus.DEVELOPMENT);
		when(schemaInfoStore.getSchemaInfo(schemaId)).thenReturn(schemaInfo);

		Assertions.assertThrows(BadRequestException.class, () -> schemaService.deleteSchema(schemaId));

		verify(schemaInfoStore, times(0)).markDevelopmentSchemaForDeletion(anyString());
		verify(schemaStore, times(0)).cleanSchemaProject(anyString());
		verify(messageBus, times(0)).publishMessage(anyString(), anyString());
		verify(auditLogger, times(1)).schemaDeletedFailure(Collections.singletonList(schemaId));
	}

	@Test
	public void testDeleteSchema_ObsoleteStatusRejected() throws ApplicationException, NotFoundException {
		String schemaId = "os:wks:well:1.1.1";
		SchemaInfo schemaInfo = getMockSchemaInfo_Published_InternalScope();
		schemaInfo.setStatus(SchemaStatus.OBSOLETE);
		when(schemaInfoStore.getSchemaInfo(schemaId)).thenReturn(schemaInfo);

		Assertions.assertThrows(BadRequestException.class, () -> schemaService.deleteSchema(schemaId));

		verify(schemaInfoStore, times(0)).markDevelopmentSchemaForDeletion(anyString());
		verify(schemaStore, times(0)).cleanSchemaProject(anyString());
		verify(messageBus, times(0)).publishMessage(anyString(), anyString());
		verify(auditLogger, times(1)).schemaDeletedFailure(Collections.singletonList(schemaId));
	}

	@Test
	public void testDeleteSchema_NotFound() throws ApplicationException, NotFoundException {
		String schemaId = "os:wks:well:1.1.1";
		when(schemaInfoStore.getSchemaInfo(schemaId)).thenThrow(new NotFoundException("not found"));

		Assertions.assertThrows(NotFoundException.class, () -> schemaService.deleteSchema(schemaId));

		verify(schemaInfoStore, times(0)).markDevelopmentSchemaForDeletion(anyString());
		verify(schemaStore, times(0)).cleanSchemaProject(anyString());
		verify(messageBus, times(0)).publishMessage(anyString(), anyString());
		verify(auditLogger, times(1)).schemaDeletedFailure(Collections.singletonList(schemaId));
	}

	@Test
	public void testDeleteSchema_EmptySchemaId() {
		Assertions.assertThrows(BadRequestException.class, () -> schemaService.deleteSchema(""));

		verify(auditLogger, times(1)).schemaDeletedFailure(any());
		verifyNoInteractions(schemaInfoStore);
	}

	@Test
	public void testDeleteSchema_MetadataNoLongerEligible() throws ApplicationException, NotFoundException {
		String schemaId = "os:wks:well:1.1.1";
		SchemaInfo schemaInfo = getMockSchemaInfo_development_status();
		when(headers.getPartitionId()).thenReturn("tenant1");
		when(schemaInfoStore.getSchemaInfo(schemaId)).thenReturn(schemaInfo);
		when(schemaInfoStore.findSchemaIdsReferencing(schemaId)).thenReturn(Collections.emptyList());
		when(schemaInfoStore.markDevelopmentSchemaForDeletion(schemaId)).thenReturn(false);

		Assertions.assertThrows(BadRequestException.class, () -> schemaService.deleteSchema(schemaId));

		verify(schemaInfoStore, times(1)).markDevelopmentSchemaForDeletion(schemaId);
		verify(schemaStore, never()).cleanSchemaProject(anyString());
		verify(messageBus, times(0)).publishMessage(anyString(), anyString());
		verify(auditLogger, times(1)).schemaDeletedFailure(Collections.singletonList(schemaId));
		verify(auditLogger, times(0)).schemaDeletedSuccess(any());
	}

	@Test
	public void testRetryDeleteResumesAfterEventPublicationFails() throws Exception {
		String schemaId = "os:wks:well:1.1.1";
		when(schemaInfoStore.getSchemaInfo(schemaId))
				.thenReturn(getMockSchemaInfo_development_status())
				.thenThrow(new NotFoundException(SchemaConstants.SCHEMA_NOT_PRESENT));
		when(schemaInfoStore.markDevelopmentSchemaForDeletion(schemaId)).thenReturn(true);
		stubPendingDelete(schemaId, false);
		when(schemaStore.cleanSchemaProject(schemaId)).thenReturn(true);
		doThrow(new IllegalStateException("event transport failed")).doNothing()
				.when(messageBus).publishMessage(schemaId, SchemaConstants.SCHEMA_DELETE_EVENT_TYPE);

		Assertions.assertThrows(IllegalStateException.class, () -> schemaService.deleteSchema(schemaId));
		schemaService.deleteSchema(schemaId);

		verify(schemaInfoStore).markDevelopmentSchemaForDeletion(schemaId);
		verify(schemaStore, times(2)).cleanSchemaProject(schemaId);
		verify(messageBus, times(2)).publishMessage(schemaId, SchemaConstants.SCHEMA_DELETE_EVENT_TYPE);
		verify(auditLogger).schemaDeletedFailure(Collections.singletonList(schemaId));
		verify(auditLogger).schemaDeletedSuccess(Collections.singletonList(schemaId));
	}

	@Test
	public void testDeleteSchema_BlobCleanupFailureLeavesDeletePending()
			throws ApplicationException, NotFoundException {
		String schemaId = "os:wks:well:1.1.1";
		SchemaInfo schemaInfo = getMockSchemaInfo_development_status();
		when(headers.getPartitionId()).thenReturn("tenant1");
		when(schemaInfoStore.getSchemaInfo(schemaId)).thenReturn(schemaInfo);
		when(schemaInfoStore.findSchemaIdsReferencing(schemaId)).thenReturn(Collections.emptyList());
		when(schemaInfoStore.markDevelopmentSchemaForDeletion(schemaId)).thenReturn(true);
		stubPendingDelete(schemaId, false);
		when(schemaStore.cleanSchemaProject(schemaId)).thenReturn(false);

		Assertions.assertThrows(ApplicationException.class, () -> schemaService.deleteSchema(schemaId));

		InOrder cleanupOrder = inOrder(schemaInfoStore, schemaStore);
		cleanupOrder.verify(schemaInfoStore).markDevelopmentSchemaForDeletion(schemaId);
		cleanupOrder.verify(schemaStore).cleanSchemaProject(schemaId);
		verify(messageBus, times(0)).publishMessage(anyString(), anyString());
		verify(auditLogger, times(1)).schemaDeletedFailure(Collections.singletonList(schemaId));
		verify(auditLogger, times(0)).schemaDeletedSuccess(any());
		verify(log).error(contains("Schema delete pending: blob cleanup failed"));
	}

	private SchemaInfo getMockSchemaInfo_development_shared_status() {
		return SchemaInfo.builder()
				.schemaIdentity(
						SchemaIdentity.builder().authority("os").source("wks").entityType("well").schemaVersionMajor(1L)
								.schemaVersionMinor(1L).schemaVersionPatch(1L).id("os:wks:well:1.1.1").build())
				.dateCreated(currDate).scope(SchemaScope.SHARED).status(SchemaStatus.DEVELOPMENT).build();
	}

	@Test
	public void testDeleteSystemSchema_SuccessScenario()
			throws BadRequestException, NotFoundException, ApplicationException {
		String schemaId = "os:wks:well:1.1.1";
		SchemaInfo schemaInfo = getMockSchemaInfo_development_shared_status();
		when(schemaInfoStore.getSystemSchemaInfo(schemaId)).thenReturn(schemaInfo);
		when(schemaInfoStore.findSystemSchemaIdsReferencing(schemaId)).thenReturn(Collections.emptyList());
		when(schemaInfoStore.markDevelopmentSystemSchemaForDeletion(schemaId)).thenReturn(true);
		stubPendingDelete(schemaId, true);
		when(schemaStore.cleanSystemSchemaProject(schemaId)).thenReturn(true);

		schemaService.deleteSystemSchema(schemaId);

		InOrder cleanupOrder = inOrder(schemaInfoStore, schemaStore);
		cleanupOrder.verify(schemaInfoStore).markDevelopmentSystemSchemaForDeletion(schemaId);
		cleanupOrder.verify(schemaStore).cleanSystemSchemaProject(schemaId);
		verify(messageBus, times(1)).publishMessageForSystemSchema(schemaId, SchemaConstants.SCHEMA_DELETE_EVENT_TYPE);
		verify(auditLogger, times(1)).systemSchemaDeletedSuccess(Collections.singletonList(schemaId));
	}

	@Test
	public void testDeleteSystemSchema_BlobCleanupFailureLeavesDeletePending()
			throws ApplicationException, NotFoundException {
		String schemaId = "os:wks:well:1.1.1";
		SchemaInfo schemaInfo = getMockSchemaInfo_development_shared_status();
		when(schemaInfoStore.getSystemSchemaInfo(schemaId)).thenReturn(schemaInfo)
				.thenThrow(new NotFoundException(SchemaConstants.SCHEMA_NOT_PRESENT));
		when(schemaInfoStore.findSystemSchemaIdsReferencing(schemaId)).thenReturn(Collections.emptyList());
		when(schemaInfoStore.markDevelopmentSystemSchemaForDeletion(schemaId)).thenReturn(true);
		stubPendingDelete(schemaId, true);
		when(schemaStore.cleanSystemSchemaProject(schemaId)).thenReturn(false, true);

		Assertions.assertThrows(ApplicationException.class, () -> schemaService.deleteSystemSchema(schemaId));

		InOrder cleanupOrder = inOrder(schemaInfoStore, schemaStore);
		cleanupOrder.verify(schemaInfoStore).markDevelopmentSystemSchemaForDeletion(schemaId);
		cleanupOrder.verify(schemaStore).cleanSystemSchemaProject(schemaId);
		verify(messageBus, times(0)).publishMessageForSystemSchema(anyString(), anyString());
		verify(auditLogger, times(1)).systemSchemaDeletedFailure(Collections.singletonList(schemaId));
		verify(log).error(contains("Schema delete pending: blob cleanup failed"));

		schemaService.deleteSystemSchema(schemaId);
		verify(schemaInfoStore).markDevelopmentSystemSchemaForDeletion(schemaId);
		verify(schemaStore, times(2)).cleanSystemSchemaProject(schemaId);
		verify(messageBus).publishMessageForSystemSchema(schemaId, SchemaConstants.SCHEMA_DELETE_EVENT_TYPE);
		verify(auditLogger).systemSchemaDeletedSuccess(Collections.singletonList(schemaId));
	}

	@Test
	public void testDeleteSystemSchema_BlockedWhenReferenced()
			throws BadRequestException, NotFoundException, ApplicationException {
		String schemaId = "os:wks:well:1.1.1";
		String dependentId = "os:wks:wellbore:2.0.0";
		SchemaInfo schemaInfo = getMockSchemaInfo_development_shared_status();
		when(schemaInfoStore.getSystemSchemaInfo(schemaId)).thenReturn(schemaInfo);
		when(schemaInfoStore.findSystemSchemaIdsReferencing(schemaId))
				.thenReturn(List.of(dependentId));

		BadRequestException ex = Assertions.assertThrows(BadRequestException.class,
				() -> schemaService.deleteSystemSchema(schemaId));
		assertTrue(ex.getMessage().contains(dependentId));

		verify(schemaInfoStore, times(0)).markDevelopmentSystemSchemaForDeletion(anyString());
		verify(messageBus, times(0)).publishMessageForSystemSchema(anyString(), anyString());
		verify(auditLogger, times(1)).systemSchemaDeletedFailure(Collections.singletonList(schemaId));
	}

	@Test
	public void testDeleteSystemSchema_BlockedWhenPrivateTenantReferences()
			throws BadRequestException, NotFoundException, ApplicationException {
		String schemaId = "os:wks:well:1.1.1";
		String privateDependentId = "os:wks:wellbore-private:3.0.0";
		SchemaInfo schemaInfo = getMockSchemaInfo_development_shared_status();
		when(schemaInfoStore.getSystemSchemaInfo(schemaId)).thenReturn(schemaInfo);
		when(schemaInfoStore.findSystemSchemaIdsReferencing(schemaId))
				.thenReturn(List.of(privateDependentId));

		BadRequestException ex = Assertions.assertThrows(BadRequestException.class,
				() -> schemaService.deleteSystemSchema(schemaId));
		assertTrue(ex.getMessage().contains(privateDependentId));

		verify(schemaInfoStore, times(0)).markDevelopmentSystemSchemaForDeletion(anyString());
		verify(messageBus, times(0)).publishMessageForSystemSchema(anyString(), anyString());
		verify(auditLogger, times(1)).systemSchemaDeletedFailure(Collections.singletonList(schemaId));
	}

	@Test
	public void testGetSchemaReferences_ReturnsSortedDependents()
			throws BadRequestException, NotFoundException, ApplicationException {
		String schemaId = "os:wks:well:1.1.1";
		SchemaInfo schemaInfo = getMockSchemaInfo_development_status();
		when(schemaInfoStore.getSchemaInfo(schemaId)).thenReturn(schemaInfo);
		when(schemaInfoStore.findSchemaIdsReferencing(schemaId))
				.thenReturn(List.of("os:wks:z:1.0.0", "os:wks:a:1.0.0"));

		SchemaReferencesResponse response = schemaService.getSchemaReferences(schemaId);

		assertEquals(schemaId, response.getId());
		assertEquals(List.of("os:wks:a:1.0.0", "os:wks:z:1.0.0"), response.getReferencingSchemaIds());
	}

	@Test
	public void testGetSchemaReferences_EmptyWhenNone()
			throws BadRequestException, NotFoundException, ApplicationException {
		String schemaId = "os:wks:well:1.1.1";
		SchemaInfo schemaInfo = getMockSchemaInfo_development_status();
		when(schemaInfoStore.getSchemaInfo(schemaId)).thenReturn(schemaInfo);
		when(schemaInfoStore.findSchemaIdsReferencing(schemaId)).thenReturn(Collections.emptyList());

		SchemaReferencesResponse response = schemaService.getSchemaReferences(schemaId);

		assertEquals(schemaId, response.getId());
		assertTrue(response.getReferencingSchemaIds().isEmpty());
	}

	@Test
	public void testGetSchemaReferences_NotFound() throws ApplicationException, NotFoundException {
		String schemaId = "os:wks:well:1.1.1";
		when(schemaInfoStore.getSchemaInfo(schemaId)).thenThrow(new NotFoundException("not found"));

		Assertions.assertThrows(NotFoundException.class, () -> schemaService.getSchemaReferences(schemaId));
	}

	@Test
	public void testGetSystemSchemaReferences_ReturnsDependents()
			throws BadRequestException, NotFoundException, ApplicationException {
		String schemaId = "os:wks:well:1.1.1";
		String dependentId = "os:wks:wellbore:2.0.0";
		SchemaInfo schemaInfo = getMockSchemaInfo_development_shared_status();
		when(schemaInfoStore.getSystemSchemaInfo(schemaId)).thenReturn(schemaInfo);
		when(schemaInfoStore.findSystemSchemaIdsReferencing(schemaId))
				.thenReturn(List.of(dependentId));

		SchemaReferencesResponse response = schemaService.getSystemSchemaReferences(schemaId);

		assertEquals(schemaId, response.getId());
		assertEquals(List.of(dependentId), response.getReferencingSchemaIds());
	}

	@Test
	public void testDeleteSystemSchema_PublishedStatusRejected() throws ApplicationException, NotFoundException {
		String schemaId = "os:wks:well:1.1.1";
		SchemaInfo schemaInfo = getMockSchemaInfo_Published_SharedScope();
		when(schemaInfoStore.getSystemSchemaInfo(schemaId)).thenReturn(schemaInfo);

		Assertions.assertThrows(BadRequestException.class, () -> schemaService.deleteSystemSchema(schemaId));

		verify(schemaInfoStore, times(0)).markDevelopmentSystemSchemaForDeletion(anyString());
		verify(schemaStore, times(0)).cleanSystemSchemaProject(anyString());
		verify(messageBus, times(0)).publishMessageForSystemSchema(anyString(), anyString());
		verify(auditLogger, times(1)).systemSchemaDeletedFailure(Collections.singletonList(schemaId));
	}

	@Test
	public void testDeleteSystemSchema_NotFound() throws ApplicationException, NotFoundException {
		String schemaId = "os:wks:well:1.1.1";
		when(schemaInfoStore.getSystemSchemaInfo(schemaId)).thenThrow(new NotFoundException("not found"));

		Assertions.assertThrows(NotFoundException.class, () -> schemaService.deleteSystemSchema(schemaId));

		verify(schemaInfoStore, times(0)).markDevelopmentSystemSchemaForDeletion(anyString());
		verify(messageBus, times(0)).publishMessageForSystemSchema(anyString(), anyString());
		verify(auditLogger, times(1)).systemSchemaDeletedFailure(Collections.singletonList(schemaId));
	}

	@Test
	public void testDeleteSystemSchema_EmptySchemaId() {
		Assertions.assertThrows(BadRequestException.class, () -> schemaService.deleteSystemSchema(""));

		verify(auditLogger, times(1)).systemSchemaDeletedFailure(any());
		verifyNoInteractions(schemaInfoStore);
	}
}