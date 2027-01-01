package org.opengroup.osdu.schema.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;

import org.apache.commons.lang3.StringUtils;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.opengroup.osdu.schema.constants.SchemaConstants.CompositionTags;
import org.opengroup.osdu.schema.constants.SchemaConstants.SkipTags;
import org.opengroup.osdu.schema.validation.version.model.SchemaPatch;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DatabindException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
public class JSONUtilTest {
	
	@InjectMocks
	JSONUtil jsonUtil;
	
	private EnumSet<CompositionTags> compositionTags = EnumSet.allOf(CompositionTags.class);

	private final ObjectMapper mapper = new ObjectMapper();

	@Test
	public void testGetCleanJSON() throws IOException {
		String testJSON = new FileUtils().read("/schema_compare/schema-with-all-permissible-changes.json");
		JsonNode cleanJSON = jsonUtil.getCleanJSON(testJSON);
		assertTrue(verifyCleanJSON(cleanJSON));
	}
	
	@Test
	public void testGetCleanJSON_RemovesTransformationTagValuesFromArrays() {
		JsonNode cleanJSON = jsonUtil.getCleanJSON(
				"{\"required\":[\"kind\",\"x-osdu-indexing\",\"id\"],\"x-osdu-review-status\":\"Accepted\"}");

		assertEquals("[\"kind\",\"id\"]", cleanJSON.get("required").toString());
		assertFalse(cleanJSON.has("x-osdu-review-status"));
	}

	@Test
	public void testFindJSONDiff_ReturnsPatchPerChange() {
		JsonNode source = mapper.readTree("""
				{"properties": {"name": {"type": "string"}, "legacy": {"type": "string"}}}""");
		JsonNode target = mapper.readTree("""
				{"properties": {"name": {"type": "integer"}, "code": {"type": "string"}}}""");

		List<SchemaPatch> patches = jsonUtil.findJSONDiff(source, target);

		assertEquals(3, patches.size());
		SchemaPatch replace = patchAt(patches, "/properties/name/type");
		assertEquals("replace", replace.getOp());
		assertEquals("integer", replace.getValue().asString());
		SchemaPatch remove = patchAt(patches, "/properties/legacy");
		assertEquals("remove", remove.getOp());
		assertNull(remove.getValue());
		SchemaPatch add = patchAt(patches, "/properties/code");
		assertEquals("add", add.getOp());
		assertEquals(mapper.readTree("{\"type\": \"string\"}"), add.getValue());
	}

	@Test
	public void testFindJSONDiff_IdenticalSchemas_ReturnsNoPatches() {
		JsonNode source = mapper.readTree("{\"properties\": {\"name\": {\"type\": \"string\"}}}");

		assertTrue(jsonUtil.findJSONDiff(source, source.deepCopy()).isEmpty());
	}

	@Test
	public void testJSONCleaner_CollectsRefsAndStripsSkipAndTransformationTags() {
		JsonNode root = mapper.readTree("""
				{
				  "description": "root",
				  "properties": {
				    "data": {
				      "allOf": [
				        {"$ref": "#/definitions/osdu:wks:AbstractCommonResources:1.0.0", "title": "Common"},
				        {"type": "object", "required": ["Name", "x-osdu-hidden"]}
				      ]
				    },
				    "x-osdu-indexing": {"type": "nested"}
				  },
				  "required": ["kind", "x-osdu-flag"]
				}""");

		Map<String, String> refs = jsonUtil.new JSONCleaner(root).cleanAndGetRef();

		assertEquals(Map.of("/properties/data/allOf/0/$ref", "\"#/definitions/osdu:wks:AbstractCommonResources:1.0.0\""), refs);
		assertFalse(root.has("description"));
		assertFalse(root.get("properties").has("x-osdu-indexing"));
		// title directly inside a composition element is kept for later comparison
		assertEquals("Common", root.at("/properties/data/allOf/0/title").asString());
		assertEquals("[\"Name\"]", root.at("/properties/data/allOf/1/required").toString());
		assertEquals("[\"kind\"]", root.get("required").toString());
	}

	private static SchemaPatch patchAt(List<SchemaPatch> patches, String path) {
		return patches.stream().filter(patch -> path.equals(patch.getPath())).findFirst()
				.orElseThrow(() -> new AssertionError("No patch for " + path + " in " + patches));
	}

	public boolean verifyCleanJSON(JsonNode inputJSON) throws DatabindException, JacksonException {
		EnumSet<SkipTags> skipTags = EnumSet.allOf(SkipTags.class);
		Map<String, JsonNode> flattenedJSON = new JSONFlattener(inputJSON).flatten();
		
		for(String key : flattenedJSON.keySet()) {
			System.out.println("key "+key);
			boolean isTitleTag =StringUtils.substringAfterLast(key, "/").equals("title");
			if(isTitleTag) {
				String[] tags = key.split("/");
				boolean compositionTagContainsTitleTag = compositionTags.stream().anyMatch(tag -> tag.getValue().equals(tags[tags.length-3]));
				if(compositionTagContainsTitleTag)
					continue;
			}
			
			if(skipTags.stream().anyMatch(element -> 
			
			element.getValue().equals(StringUtils.substringAfterLast(key, "/")))) {
				return false;
			}
		}
		
		return true;
	}
	
	class JSONFlattener {

		private final Map<String, JsonNode> json = new LinkedHashMap<>(64);
		private final JsonNode root;
		JSONFlattener(JsonNode node) {
			this.root = Objects.requireNonNull(node);
		}

		public Map<String, JsonNode> flatten() {
			process(root, "");
			return json;
		}
		
		private void process(JsonNode node, String prefix) {
			if (node.isObject()) {
				ObjectNode object = (ObjectNode) node;
				object
				.properties().iterator()
				.forEachRemaining(
						entry -> {
							process(entry.getValue(), prefix + "/" + entry.getKey());
						});
			} else if (node.isArray()) {
				ArrayNode array = (ArrayNode) node;
				AtomicInteger counter = new AtomicInteger();
				array
				.values().iterator()
				.forEachRemaining(
						item -> {
							process(item, prefix + "/" + counter.getAndIncrement());
						});
			} else {
				json.put(prefix, node);
			}
		}
		
		
	}

}
