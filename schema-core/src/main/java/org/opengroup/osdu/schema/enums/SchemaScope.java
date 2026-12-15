package org.opengroup.osdu.schema.enums;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(title = "Schema Scope", description = "Schema visibility — INTERNAL or SHARED. System-assigned by create/update API: private schema API → INTERNAL; system schema API (`/schemas/system`) → SHARED. Not client-selectable.", example = "INTERNAL")
public enum SchemaScope {

    INTERNAL, SHARED

}
