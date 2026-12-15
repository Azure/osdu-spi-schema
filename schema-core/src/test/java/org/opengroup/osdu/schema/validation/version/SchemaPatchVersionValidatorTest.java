package org.opengroup.osdu.schema.validation.version;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.opengroup.osdu.core.common.logging.JaxRsDpsLog;
import org.opengroup.osdu.schema.constants.SchemaConstants;
import org.opengroup.osdu.schema.exceptions.ApplicationException;
import org.opengroup.osdu.schema.exceptions.SchemaVersionException;
import org.opengroup.osdu.schema.util.JSONUtil;
import org.opengroup.osdu.schema.validation.version.handler.SchemaValidationManager;
import org.opengroup.osdu.schema.validation.version.model.SchemaBreakingChanges;
import org.opengroup.osdu.schema.validation.version.model.SchemaHandlerVO;
import org.opengroup.osdu.schema.validation.version.model.SchemaPatch;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
public class SchemaPatchVersionValidatorTest {

	private static final String OLD_SCHEMA = """
			{"description": "v1", "properties": {"name": {"$ref": "#/definitions/Name"}},
			 "definitions": {"Name": {"type": "string", "title": "Name"}}}""";
	private static final String NEW_SCHEMA = """
			{"description": "v2", "properties": {"name": {"$ref": "#/definitions/Name"}},
			 "definitions": {"Name": {"type": "string", "pattern": "^[A-Z]"}}}""";

	@Mock
	private JaxRsDpsLog log;

	@Spy
	private JSONUtil jsonUtil = new JSONUtil();

	@Mock
	private SchemaValidationManager validationManager;

	@InjectMocks 
	private SchemaPatchVersionValidator patchVersionValidator;

	@Test 
	public void testGetType() {
		assertTrue(patchVersionValidator.getType() == SchemaValidationType.PATCH);
	}

	@Test 
	public void testHandleBreakingChanges_NoException() {
		try {
			patchVersionValidator.handleBreakingChanges(new ArrayList<SchemaBreakingChanges>());
			assertTrue(true);
		} catch (SchemaVersionException e) {
			assertTrue(false);
		}
	}

	@Test
	public void testHandleBreakingChanges_Exception() {
		List<SchemaBreakingChanges> breakingChanges = new ArrayList<SchemaBreakingChanges>();
		breakingChanges.add(new SchemaBreakingChanges(new SchemaPatch(), "It's breaking change"));
		assertThrows(SchemaVersionException.class, () -> patchVersionValidator.handleBreakingChanges(breakingChanges));
	}

	@Test
	public void testValidateVersionChange_ComparesCleanBodiesThenDefinitions() throws Exception {
		List<String> comparedPairs = new ArrayList<>();
		doAnswer(invocation -> {
			SchemaHandlerVO schemaDiff = invocation.getArgument(0);
			assertEquals(SchemaValidationType.PATCH, schemaDiff.getValidationType());
			comparedPairs.add(schemaDiff.getSourceSchema() + " -> " + schemaDiff.getTargetSchema());
			return null;
		}).when(validationManager).initiateValidationProcess(any(SchemaHandlerVO.class), anyList());

		patchVersionValidator.validateVersionChange(OLD_SCHEMA, NEW_SCHEMA);

		// descriptions/titles/patterns are stripped and definitions are compared separately from the body
		assertEquals(List.of(
				"{\"properties\":{\"name\":{\"$ref\":\"#/definitions/Name\"}}} -> {\"properties\":{\"name\":{\"$ref\":\"#/definitions/Name\"}}}",
				"{\"Name\":{\"type\":\"string\"}} -> {\"Name\":{\"type\":\"string\"}}"),
				comparedPairs);
	}

	@Test
	public void testValidateVersionChange_BreakingChangeFound_ThrowsSchemaVersionException() throws Exception {
		doAnswer(invocation -> {
			List<SchemaBreakingChanges> breakingChanges = invocation.getArgument(1);
			breakingChanges.add(new SchemaBreakingChanges(new SchemaPatch(), "It's breaking change"));
			return null;
		}).when(validationManager).initiateValidationProcess(any(SchemaHandlerVO.class), anyList());

		SchemaVersionException exception = assertThrows(SchemaVersionException.class,
				() -> patchVersionValidator.validateVersionChange(OLD_SCHEMA, NEW_SCHEMA));
		assertEquals(SchemaConstants.BREAKING_CHANGES_PATCH, exception.getMessage());
	}

	@Test
	public void testValidateVersionChange_MalformedSchema_ThrowsApplicationException() {
		ApplicationException exception = assertThrows(ApplicationException.class,
				() -> patchVersionValidator.validateVersionChange("{\"properties\": ", NEW_SCHEMA));

		assertEquals("Failed to vaildate schemas.", exception.getErrorMsg());
		verifyNoInteractions(validationManager);
	}
}
