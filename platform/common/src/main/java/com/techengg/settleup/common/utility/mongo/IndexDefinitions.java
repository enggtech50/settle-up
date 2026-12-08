package com.techengg.settleup.common.utility.mongo;

import org.springframework.data.mongodb.core.index.IndexDefinition;

import java.util.List;

/**
 * Each module declares the indexes for the collections it owns. The application applies/verifies them at
 * startup (or in the dedicated index-migration mode) so index management is explicit and versioned in source.
 */
public interface IndexDefinitions {

  record CollectionIndex(String collection, IndexDefinition definition) {
  }

  List<CollectionIndex> indexes();
}
