Feature: To verify functionality of DELETE schema Service

  Background:
    Given I generate user token and set request headers for "TENANT1"
    Given I get latest schema with authority, source, entityType as "SchemaSanityTest", "testSource", "testEntity" respectively
    Given I create a fresh development schema with "/input_payloads/postInPrivateScope_positiveScenario.json" and data-partition-id as "TENANT1"

  @SchemaServiceDelete
  Scenario: DELETE an existing development schema returns 204
    When I hit schema service DELETE API with the last created schema id and data-partition-id as "TENANT1"
    Then the schema delete service should respond back with status code "204"
    And the deleted schema is no longer retrievable with status "404"

  @SchemaServiceDelete
  Scenario: DELETE a non-existent schema returns 404
    When I hit schema service DELETE API with schema id "SchemaSanityTest:testSource:nonExistent:99.99.99" and data-partition-id as "TENANT1"
    Then the schema delete service should respond back with status code "404"

  # ADR #128 matrix: only DEVELOPMENT + INTERNAL may be deleted. PUBLISHED / OBSOLETE → 400.
  @SchemaServiceDelete
  Scenario Outline: DELETE rejects schema that is not in DEVELOPMENT status
    Given I mark the last created schema as "<status>" with "/input_payloads/postInPrivateScope_positiveScenario.json" and data-partition-id as "TENANT1"
    When I hit schema service DELETE API with the last created schema id and data-partition-id as "TENANT1"
    Then the schema delete service should respond back with status code "400"
    And the last created schema is still retrievable with status "200"

    Examples:
      | status     |
      | PUBLISHED  |
      | OBSOLETE   |

  # Block DELETE when another schema $ref's this DEVELOPMENT schema.
  @SchemaServiceDelete
  Scenario: DELETE rejects schema that is referenced by another schema via $ref
    Given I save the last created schema id as "abstract"
    And I create a development schema referencing saved schema "abstract" with "/input_payloads/postDeleteDependentWithRef.json" and data-partition-id as "TENANT1"
    When I hit schema service DELETE API with saved schema id "abstract" and data-partition-id as "TENANT1"
    Then the schema delete service should respond back with status code "400"
    And the schema delete error message should contain the last created schema id
    When I hit schema service DELETE API with the last created schema id and data-partition-id as "TENANT1"
    Then the schema delete service should respond back with status code "204"
    When I hit schema service DELETE API with saved schema id "abstract" and data-partition-id as "TENANT1"
    Then the schema delete service should respond back with status code "204"

  # GET references lists $ref dependents without deleting.
  @SchemaServiceDelete
  Scenario: GET schema references lists dependent schema ids without deleting
    Given I save the last created schema id as "abstract"
    And I create a development schema referencing saved schema "abstract" with "/input_payloads/postDeleteDependentWithRef.json" and data-partition-id as "TENANT1"
    When I hit schema service GET references API with saved schema id "abstract" and data-partition-id as "TENANT1"
    Then the schema references service should respond back with status code "200"
    And the schema references response id should be saved schema "abstract"
    And the schema references response should contain the last created schema id
    And the saved schema "abstract" is still retrievable with status "200" and data-partition-id as "TENANT1"

  @SchemaServiceDelete
  Scenario: GET schema references returns empty list when no dependents
    When I hit schema service GET references API with the last created schema id and data-partition-id as "TENANT1"
    Then the schema references service should respond back with status code "200"
    And the schema references response should have an empty referencingSchemaIds list

  @SchemaServiceDelete
  Scenario: GET schema references for missing schema returns 404
    When I hit schema service GET references API with schema id "SchemaSanityTest:testSource:nonExistentRef:99.99.99" and data-partition-id as "TENANT1"
    Then the schema references service should respond back with status code "404"
