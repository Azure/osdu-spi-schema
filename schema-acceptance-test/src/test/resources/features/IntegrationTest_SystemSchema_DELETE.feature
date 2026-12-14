Feature: To verify functionality of DELETE system schema Service

  # SHARED DEVELOPMENT schemas are deletable via system API with SA auth.
  Background:
    Given I generate user token and set request headers for "TENANT1"
    Given I get latest schema with authority, source, entityType as "SchemaSanityTest", "testSource", "testEntity" respectively
    Given I generate user token and set request headers for system API
    Given I hit system schema PUT API with "/input_payloads/postInPrivateScope_positiveScenario.json" and mark schema as "DEVELOPMENT" for next major version

  @SystemSchemaDelete
  Scenario: DELETE an existing DEVELOPMENT system schema returns 204
    When I hit system schema DELETE API with the last created schema id
    Then the system schema delete service should respond back with status code "204"
    And the deleted system schema is no longer retrievable with status "404" and data-partition-id as "TENANT1"

  @SystemSchemaDelete
  Scenario: DELETE a non-existent system schema returns 404
    When I hit system schema DELETE API with schema id "SchemaSanityTest:testSource:nonExistentSystem:99.99.99"
    Then the system schema delete service should respond back with status code "404"

  @SystemSchemaDelete
  Scenario Outline: DELETE rejects system schema that is not in DEVELOPMENT status
    Given I mark the last created system schema as "<status>" with "/input_payloads/postInPrivateScope_positiveScenario.json"
    When I hit system schema DELETE API with the last created schema id
    Then the system schema delete service should respond back with status code "400"

    Examples:
      | status     |
      | PUBLISHED  |
      | OBSOLETE   |

  # Block DELETE when another system schema $ref's this DEVELOPMENT schema.
  @SystemSchemaDelete
  Scenario: DELETE rejects system schema that is referenced by another system schema via $ref
    Given I save the last created schema id as "abstract"
    And I create a development system schema referencing saved schema "abstract" with "/input_payloads/postDeleteDependentWithRef.json"
    When I hit system schema DELETE API with saved schema id "abstract"
    Then the system schema delete service should respond back with status code "400"
    And the schema delete error message should contain the last created schema id
    When I hit system schema DELETE API with the last created schema id
    Then the system schema delete service should respond back with status code "204"
    When I hit system schema DELETE API with saved schema id "abstract"
    Then the system schema delete service should respond back with status code "204"

  # Private tenant $ref must block SHARED DEVELOPMENT DELETE.
  @SystemSchemaDelete
  Scenario: DELETE rejects system schema that is referenced by a private tenant schema via $ref
    Given I save the last created schema id as "abstract"
    And I generate user token and set request headers for "TENANT1"
    And I create a development schema referencing saved schema "abstract" with "/input_payloads/postDeleteDependentWithRef.json" and data-partition-id as "TENANT1"
    And I generate user token and set request headers for system API
    When I hit system schema DELETE API with saved schema id "abstract"
    Then the system schema delete service should respond back with status code "400"
    And the schema delete error message should contain the last created schema id
    When I hit system schema GET references API with saved schema id "abstract"
    Then the schema references service should respond back with status code "200"
    And the schema references response should contain the last created schema id
    And I generate user token and set request headers for "TENANT1"
    When I hit schema service DELETE API with the last created schema id and data-partition-id as "TENANT1"
    Then the schema delete service should respond back with status code "204"
    And I generate user token and set request headers for system API
    When I hit system schema DELETE API with saved schema id "abstract"
    Then the system schema delete service should respond back with status code "204"

  # GET system references lists $ref dependents without deleting (ADR AC-4).
  @SystemSchemaDelete
  Scenario: GET system schema references lists dependent schema ids without deleting
    Given I save the last created schema id as "abstract"
    And I create a development system schema referencing saved schema "abstract" with "/input_payloads/postDeleteDependentWithRef.json"
    When I hit system schema GET references API with saved schema id "abstract"
    Then the schema references service should respond back with status code "200"
    And the schema references response id should be saved schema "abstract"
    And the schema references response should contain the last created schema id
    And the saved schema "abstract" is still retrievable with status "200" and data-partition-id as "TENANT1"

  @SystemSchemaDelete
  Scenario: GET system schema references returns empty list when no dependents
    When I hit system schema GET references API with the last created schema id
    Then the schema references service should respond back with status code "200"
    And the schema references response should have an empty referencingSchemaIds list

  @SystemSchemaDelete
  Scenario: GET system schema references for missing schema returns 404
    When I hit system schema GET references API with schema id "SchemaSanityTest:testSource:nonExistentSystemRef:99.99.99"
    Then the schema references service should respond back with status code "404"
