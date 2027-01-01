/*
 * Copyright 2026 Google LLC
 * Copyright 2026 EPAM Systems, Inc
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.opengroup.osdu.schema.model;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Schema(title = "Schema References Response",
    description = "Lists schema ids that $ref the queried schema (private: same tenant store; system: system store plus private tenant catalogs)")
@JsonPropertyOrder({"id", "referencingSchemaIds"})
public class SchemaReferencesResponse {

  @Schema(description = "The system id of the queried schema", example = "osdu:wks:wellbore:1.0.0")
  private String id;

  @ArraySchema(schema = @Schema(description = "Schema id that $ref's the queried schema",
      example = "osdu:wks:well:2.0.0"))
  private List<String> referencingSchemaIds;
}
