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

package org.opengroup.osdu.schema.di;

import java.util.ArrayList;
import java.util.List;
import org.opengroup.osdu.core.common.model.http.DpsHeaders;
import org.opengroup.osdu.core.common.model.tenant.TenantInfo;
import org.opengroup.osdu.core.common.multitenancy.ITenantInfoService;
import org.opengroup.osdu.core.common.provider.interfaces.ITenantFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.context.annotation.RequestScope;

@RequestScope
@Service
public class TenantInfoService implements ITenantInfoService {

  private final ITenantFactory tenantFactory;
  private final DpsHeaders headers;

  public TenantInfoService(ITenantFactory tenantFactory, DpsHeaders headers) {
    this.tenantFactory = tenantFactory;
    this.headers = headers;
  }

  @Override
  public TenantInfo getTenantInfo() {
    return tenantFactory.getTenantInfo(headers.getPartitionId());
  }

  @Override
  public List<TenantInfo> getAllTenantInfos() {
    return new ArrayList<>(tenantFactory.listTenantInfo());
  }
}
