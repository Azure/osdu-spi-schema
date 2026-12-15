// Copyright 2017-2026, Schlumberger
//
// Licensed under the Apache License, Version 2.0 (the "License");
// you may not use this file except in compliance with the License.
// You may obtain a copy of the License at
//
//      http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing, software
// distributed under the License is distributed on an "AS IS" BASIS,
// WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
// See the License for the specific language governing permissions and
// limitations under the License.

package org.opengroup.osdu.schema.provider.interfaces.schemainfostore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.withSettings;

import java.util.List;

import org.apache.commons.lang3.NotImplementedException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Answers;
import org.opengroup.osdu.schema.exceptions.ApplicationException;
import org.opengroup.osdu.schema.model.QueryParams;
import org.opengroup.osdu.schema.model.SchemaInfo;
import org.opengroup.osdu.schema.model.SchemaInfoPage;
import org.opengroup.osdu.schema.model.SchemaRequest;

class ISchemaInfoStoreTest {

    private ISchemaInfoStore store;
    private QueryParams queryParams;

    @BeforeEach
    void setUp() {
        store = mock(ISchemaInfoStore.class, withSettings().defaultAnswer(Answers.CALLS_REAL_METHODS));
        queryParams = QueryParams.builder().limit(1).build();
    }

    @Test
    void getSchemaInfoPage_defaultsToFullTenantList() throws ApplicationException {
        List<SchemaInfo> schemaInfos = List.of(new SchemaInfo(), new SchemaInfo(), new SchemaInfo());
        doReturn(schemaInfos).when(store).getSchemaInfoList(queryParams, "tenant");

        SchemaInfoPage page = store.getSchemaInfoPage(queryParams, "tenant", 1);

        assertSame(schemaInfos, page.getSchemaInfos());
        assertEquals(3, page.getTotalCount());
    }

    @Test
    void getSystemSchemaInfoPage_defaultsToFullSystemList() throws ApplicationException {
        List<SchemaInfo> schemaInfos = List.of(new SchemaInfo(), new SchemaInfo());
        doReturn(schemaInfos).when(store).getSystemSchemaInfoList(queryParams);

        SchemaInfoPage page = store.getSystemSchemaInfoPage(queryParams, 1);

        assertSame(schemaInfos, page.getSchemaInfos());
        assertEquals(2, page.getTotalCount());
    }

    @Test
    void systemSchemaAndDeleteDefaults_areNotImplemented() {
        assertThrows(NotImplementedException.class,
            () -> store.createSystemSchemaInfo(new SchemaRequest()));
        assertThrows(NotImplementedException.class,
            () -> store.updateSystemSchemaInfo(new SchemaRequest()));
        assertThrows(NotImplementedException.class,
            () -> store.getSystemSchemaInfo("schema-id"));
        assertThrows(NotImplementedException.class,
            () -> store.getSystemSchemaInfoList(queryParams));
        assertThrows(NotImplementedException.class,
            () -> store.isUniqueSystemSchema("schema-id"));
        assertThrows(NotImplementedException.class,
            () -> store.cleanSystemSchema("schema-id"));
    }

    @Test
    void deleteAndReferenceDefaults_areNotImplemented() {
        assertThrows(NotImplementedException.class,
            () -> store.markDevelopmentSchemaForDeletion("schema-id"));
        assertThrows(NotImplementedException.class,
            () -> store.markDevelopmentSystemSchemaForDeletion("schema-id"));
        assertThrows(NotImplementedException.class,
            () -> store.findSchemaIdsReferencing("schema-id"));
        assertThrows(NotImplementedException.class,
            () -> store.findSystemSchemaIdsReferencing("schema-id"));
    }

    @Test
    void completePendingDelete_defaultReturnsFalse() throws ApplicationException {
        assertFalse(store.completePendingDelete("schema-id", true, () -> { }));
    }
}
