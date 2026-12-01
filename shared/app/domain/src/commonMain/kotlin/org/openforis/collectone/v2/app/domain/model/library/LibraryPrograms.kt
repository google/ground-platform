/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License
 * is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express
 * or implied. See the License for the specific language governing permissions and limitations under
 * the License.
 */
package org.openforis.collectone.v2.app.domain.model.library

/**
 * Reporting programs, regulations, and certification frameworks a survey can report to
 * (`SurveyDef.program_ids`), offered from its Purpose Packs' [PurposePack.programIds].
 */
object LibraryPrograms {
  private val LABELS =
    mapOf(
      "eudr" to "EU Deforestation Regulation (EUDR)",
      "uk_frc" to "UK Forest Risk Commodities",
      "rainforest_alliance" to "Rainforest Alliance",
      "fairtrade" to "Fairtrade",
      "organic" to "Organic / IFOAM",
      "agstack" to "AgStack Asset Registry",
      "ferm" to "Framework for Ecosystem Restoration Monitoring (FERM)",
      "gbf_target_2" to "Kunming-Montreal GBF Target 2 (Restoration)",
      "bonn_challenge" to "Bonn Challenge / AFR100",
      "gd_pame" to "Global Database on Protected Area Management Effectiveness (GD-PAME)",
      "mett" to "Management Effectiveness Tracking Tool (METT-4)",
      "imet" to "Integrated Management Effectiveness Tool (IMET)",
      "smart" to "Spatial Monitoring and Reporting Tool (SMART)",
      "gbf_target_3" to "Kunming-Montreal GBF Target 3 (30x30)",
      "pame" to "Protected area management effectiveness",
      "landmark" to "LandMark Indigenous & Community Lands",
      "icca" to "ICCA Registry (Territories of Life)",
      "vggt" to "FAO Voluntary Guidelines on Responsible Governance of Tenure (VGGT)",
      "fdap" to "Forest Data Partnership (FDaP)",
      "fao_lccs" to "FAO Land Cover Classification System (LCCS)",
      "fao_fra" to "FAO Global Forest Resources Assessment (FRA)",
      "open_foris" to "Open Foris (Collect Earth / Arena)",
      "redd_plus" to "REDD+ (UNFCCC)",
      "tfff" to "Tropical Forest Forever Facility (TFFF)",
      "art_trees" to "ART-TREES",
      "vcs" to "Verra Verified Carbon Standard (VCS)",
      "fsc" to "Forest Stewardship Council (FSC)",
      "pefc" to "Programme for the Endorsement of Forest Certification (PEFC)",
      "flegt" to "EU FLEGT / VPA",
    )

  private val DESCRIPTIONS =
    mapOf(
      "eudr" to
        "EU regulation requiring operators to prove cattle, cocoa, coffee, oil palm, rubber, " +
          "soya, and wood were produced on land not deforested after 31 December 2020, with " +
          "plot geolocation in their due diligence statements.",
      "uk_frc" to
        "UK Environment Act rules barring large businesses from using forest-risk commodities " +
          "grown on illegally deforested land, backed by annual due diligence reports.",
      "rainforest_alliance" to
        "Sustainable agriculture certification covering farm practices, deforestation, worker " +
          "rights, and farm-level traceability.",
      "fairtrade" to
        "Certification guaranteeing minimum prices and premiums to producer organizations, " +
          "with environmental and deforestation-free requirements.",
      "organic" to
        "Organic production standards (IFOAM family) verified through farm inspections and " +
          "internal control systems for smallholder groups.",
      "agstack" to
        "Linux Foundation open registry that assigns field boundaries a unique, anonymous GeoID " +
          "so plots can be referenced across systems.",
      "ferm" to
        "FAO's platform for reporting restoration areas and progress to the UN Decade on " +
          "Ecosystem Restoration and GBF Target 2.",
      "gbf_target_2" to
        "Global Biodiversity Framework goal to have at least 30% of degraded ecosystems under " +
          "effective restoration by 2030 (FAO is a custodian agency).",
      "bonn_challenge" to
        "Global goal to bring 350 million hectares of degraded land into restoration, with " +
          "regional pledges such as AFR100.",
      "gd_pame" to
        "UNEP-WCMC database of protected area management effectiveness assessments, used to " +
          "report on protected area quality.",
      "mett" to
        "Questionnaire-based tool (version 4) for assessing how well a protected area is " +
          "managed against its objectives.",
      "imet" to
        "Integrated tool for planning and evaluating protected area management, widely used in " +
          "Africa, the Caribbean, and the Pacific.",
      "smart" to
        "Ranger patrol data collection and reporting system for monitoring threats and law " +
          "enforcement in conservation areas.",
      "gbf_target_3" to
        "Global Biodiversity Framework goal to conserve at least 30% of land and sea in " +
          "protected and conserved areas by 2030 (30x30).",
      "pame" to
        "Generic protected area management effectiveness assessment, for methods other than " +
          "METT or IMET.",
      "landmark" to
        "Global platform mapping lands held or used by Indigenous Peoples and local " +
          "communities, including tenure and recognition status.",
      "icca" to
        "UNEP-WCMC registry of territories and areas conserved by Indigenous Peoples and local " +
          "communities.",
      "vggt" to
        "FAO guidelines on responsible governance of land, fisheries, and forest tenure, " +
          "including recognition of customary rights.",
      "fdap" to
        "Forest Data Partnership: open commodity and forest maps trained and validated with " +
          "shared ground-truth data.",
      "fao_lccs" to
        "FAO's standard for describing land cover classes consistently across maps and " +
          "countries.",
      "fao_fra" to
        "FAO's five-yearly global assessment of forest area, condition, and management, " +
          "including its remote sensing survey.",
      "open_foris" to
        "FAO's open-source tools for forest and land monitoring, including Collect Earth, " +
          "Collect Earth Online, and Arena.",
      "redd_plus" to
        "UNFCCC framework for results-based payments for reducing emissions from deforestation " +
          "and forest degradation, reported through FREL/FRL and BTR submissions.",
      "tfff" to
        "Tropical Forest Forever Facility: fund paying tropical forest countries per " +
          "hectare of standing forest, with deductions for deforestation and degradation.",
      "art_trees" to
        "Architecture for REDD+ Transactions' TREES standard for crediting jurisdictional " +
          "(national or subnational) emission reductions and removals, using IPCC activity " +
          "data × emission factors with Monte Carlo uncertainty.",
      "vcs" to
        "Verra's Verified Carbon Standard for project-level and jurisdictional (JNR) carbon " +
          "credits.",
      "fsc" to
        "Forest Stewardship Council certification for responsible forest management and " +
          "chain of custody.",
      "pefc" to
        "Programme for the Endorsement of Forest Certification: an umbrella for national " +
          "sustainable forest management and chain-of-custody schemes.",
      "flegt" to
        "EU Forest Law Enforcement, Governance and Trade action plan and Voluntary Partnership " +
          "Agreements for verifying timber legality.",
    )

  /** Display name of program [id], or [id] itself for programs without one. */
  fun label(id: String): String = LABELS[id] ?: id

  /** One-sentence description of program [id], or `""` for programs without one. */
  fun description(id: String): String = DESCRIPTIONS[id].orEmpty()

  /**
   * Programs offered for [packs] (in order, without duplicates), followed by any of [selected] they
   * don't offer, so programs chosen earlier stay visible.
   */
  fun offeredFor(packs: List<PurposePack>, selected: List<String> = emptyList()): List<String> {
    val offered = packs.flatMap { it.programIds }.distinct()
    return offered + selected.filterNot { it in offered }
  }
}
