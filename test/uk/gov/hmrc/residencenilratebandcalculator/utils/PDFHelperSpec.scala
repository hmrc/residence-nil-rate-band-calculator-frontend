/*
 * Copyright 2023 HM Revenue & Customs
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

package uk.gov.hmrc.residencenilratebandcalculator.utils

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.interactive.form.PDAcroForm
import org.scalatest
import play.api.Environment
import play.api.i18n.Lang
import play.api.libs.json.{JsBoolean, JsNumber, JsString, JsValue}
import play.api.mvc.{DefaultMessagesControllerComponents, MessagesControllerComponents}
import uk.gov.hmrc.residencenilratebandcalculator.models.CacheMap
import uk.gov.hmrc.residencenilratebandcalculator.{BaseSpec, Constants}

class PDFHelperSpec extends BaseSpec {
  private val injectedEnv = inject[Environment]

  val messagesControllerComponents: DefaultMessagesControllerComponents =
    inject[DefaultMessagesControllerComponents]

  private val cacheMapKey       = "aa"
  private val noDigitsInDate    = 8
  private val noDigitsInDecimal = 7

  private val cacheMapAllNonDecimalFields: CacheMap = new CacheMap(
    cacheMapKey,
    Map[String, JsValue](
      Constants.dateOfDeathId                            -> JsString("2017-05-12"),
      Constants.assetsPassingToDirectDescendantsId       -> JsBoolean(true),
      Constants.valueOfEstateId                          -> JsNumber(500000),
      Constants.chargeableEstateValueId                  -> JsNumber(450000),
      Constants.propertyInEstateId                       -> JsBoolean(false),
      Constants.propertyValueId                          -> JsNumber(9948),
      Constants.exemptionsAndReliefClaimedId             -> JsBoolean(true),
      Constants.grossingUpOnEstatePropertyId             -> JsBoolean(false),
      Constants.chargeablePropertyValueId                -> JsNumber(8893),
      Constants.chargeableInheritedPropertyValueId       -> JsNumber(8894),
      Constants.transferAnyUnusedThresholdId             -> JsBoolean(true),
      Constants.valueBeingTransferredId                  -> JsNumber(88728),
      Constants.claimDownsizingThresholdId               -> JsBoolean(false),
      Constants.datePropertyWasChangedId                 -> JsString("2017-05-13"),
      Constants.valueOfChangedPropertyId                 -> JsNumber(888),
      Constants.partOfEstatePassingToDirectDescendantsId -> JsBoolean(true),
      Constants.grossingUpOnEstateAssetsId               -> JsBoolean(false),
      Constants.valueOfAssetsPassingId                   -> JsNumber(777),
      Constants.transferAvailableWhenPropertyChangedId   -> JsBoolean(true),
      Constants.valueAvailableWhenPropertyChangedId      -> JsNumber(3333),
      Constants.thresholdCalculationResultId             -> JsNumber(229988)
    )
  )

  given Lang = Lang("en")

  private def withAcroForm[A](
      filledCacheMap: CacheMap = cacheMapAllNonDecimalFields,
      generateWelshPDF: Boolean = false
  )(test: PDAcroForm => A): A = {
    val pdfHelper = new PDFHelper {
      override val env: Environment                 = injectedEnv
      override val cc: MessagesControllerComponents = messagesControllerComponents
    }
    pdfHelper
      .generatePDF(filledCacheMap, generateWelshPDF = generateWelshPDF)
      .fold(throw new RuntimeException("Unable to get stream")) { baos =>
        val pdfDoc = Loader.loadPDF(baos.toByteArray)
        baos.close()

        try test(pdfDoc.getDocumentCatalog.getAcroForm)
        finally {
          pdfDoc.close()
          baos.close()
        }
      }
  }

  private def checkMultipleFieldValues(
      acroForm: PDAcroForm,
      baseFieldName: String,
      expectedDate: String,
      totalFields: Int
  ): IndexedSeq[scalatest.Assertion] =
    for (position <- 1 to totalFields) yield {
      val actualResult   = acroForm.getField(baseFieldName + "_0" + position).getValueAsString
      val expectedResult = expectedDate.charAt(position - 1).toString
      assert(actualResult == expectedResult, s"(position $position)")
    }

  private def describeTest(fieldName: String, isWelshTest: Boolean) = {
    val suffix = if (isWelshTest) { " in the welsh language" }
    else { "" }
    s"generate from the cache the correct PDF value for $fieldName$suffix"
  }

  private def pdfField(fieldName: String, expectedValue: String, generateWelshPDF: Boolean): Unit =
    describeTest(fieldName, isWelshTest = generateWelshPDF) in
      withAcroForm(generateWelshPDF = generateWelshPDF) { acroForm =>
        acroForm.getField(fieldName).getValueAsString mustBe expectedValue
      }

  private def yes(welsh: Option[String] = None) = welsh.fold("Yes")(identity)

  private def no(welsh: Option[String] = None) = welsh.fold("No")(identity)

  private def pdfFieldTestPart1(generateWelshPDF: Boolean): Unit = {
    describeTest("IHT435_03", isWelshTest = generateWelshPDF) in
      withAcroForm(generateWelshPDF = generateWelshPDF) { acroForm =>
        checkMultipleFieldValues(acroForm, "IHT435_03", "12052017", noDigitsInDate)
      }

    behave.like(
      pdfField(
        fieldName = "IHT435_05",
        expectedValue = yes(if (generateWelshPDF) Some("Oes") else None),
        generateWelshPDF = generateWelshPDF
      )
    )
    behave.like(pdfField(fieldName = "IHT435_06", expectedValue = "500000", generateWelshPDF = generateWelshPDF))
    behave.like(pdfField(fieldName = "IHT435_07", expectedValue = "450000", generateWelshPDF = generateWelshPDF))
    behave.like(
      pdfField(
        fieldName = "IHT435_08",
        expectedValue = no(if (generateWelshPDF) Some("Nac ydy") else None),
        generateWelshPDF = generateWelshPDF
      )
    )
    behave.like(pdfField(fieldName = "IHT435_10", expectedValue = "9948", generateWelshPDF = generateWelshPDF))

    describeTest("IHT435_10_1 to 7: decimal number of less than maximum size", isWelshTest = generateWelshPDF) in {
      val cacheMap: CacheMap = new CacheMap(
        cacheMapKey,
        Map[String, JsValue](
          Constants.percentagePassedToDirectDescendantsId -> JsString("34.8899"),
          Constants.propertyInEstateId                    -> JsBoolean(true),
          Constants.propertyPassingToDirectDescendantsId  -> JsString(Constants.some)
        )
      )
      withAcroForm(filledCacheMap = cacheMap, generateWelshPDF = generateWelshPDF) { acroForm =>
        checkMultipleFieldValues(
          acroForm = acroForm,
          baseFieldName = "IHT435_10",
          expectedDate = " 348899",
          totalFields = noDigitsInDecimal
        )
      }

    }

    describeTest("IHT435_10_1 to 7: decimal number of maximum size", isWelshTest = generateWelshPDF) in {
      val cacheMap: CacheMap = new CacheMap(
        cacheMapKey,
        Map[String, JsValue](
          Constants.percentagePassedToDirectDescendantsId -> JsString("234.8899"),
          Constants.propertyInEstateId                    -> JsBoolean(true),
          Constants.propertyPassingToDirectDescendantsId  -> JsString(Constants.some)
        )
      )
      withAcroForm(filledCacheMap = cacheMap, generateWelshPDF = generateWelshPDF) { acroForm =>
        checkMultipleFieldValues(
          acroForm = acroForm,
          baseFieldName = "IHT435_10",
          expectedDate = "2348899",
          totalFields = noDigitsInDecimal
        )
      }
    }
  }

  private def pdfFieldTestPart2(generateWelshPDF: Boolean): Unit = {
    describeTest("IHT435_10_1 to 7: decimal number with less than max mantissa", isWelshTest = generateWelshPDF) in {
      val cacheMap: CacheMap = new CacheMap(
        cacheMapKey,
        Map[String, JsValue](
          Constants.percentagePassedToDirectDescendantsId -> JsString("234.889"),
          Constants.propertyInEstateId                    -> JsBoolean(true),
          Constants.propertyPassingToDirectDescendantsId  -> JsString(Constants.some)
        )
      )
      withAcroForm(filledCacheMap = cacheMap, generateWelshPDF = generateWelshPDF) { acroForm =>
        checkMultipleFieldValues(
          acroForm = acroForm,
          baseFieldName = "IHT435_10",
          expectedDate = "2348890",
          totalFields = noDigitsInDecimal
        )
      }
    }

    behave.like(
      pdfField(
        fieldName = "IHT435_12",
        expectedValue = yes(if (generateWelshPDF) Some("Oes") else None),
        generateWelshPDF = generateWelshPDF
      )
    )

    behave.like(
      pdfField(
        fieldName = "IHT435_13",
        expectedValue = no(if (generateWelshPDF) Some("Nac ydy") else None),
        generateWelshPDF = generateWelshPDF
      )
    )

    behave.like(pdfField(fieldName = "IHT435_14", expectedValue = "8893", generateWelshPDF = generateWelshPDF))

    behave.like(pdfField(fieldName = "IHT435_15", expectedValue = "8894", generateWelshPDF = generateWelshPDF))

    behave.like(
      pdfField(
        fieldName = "IHT435_16",
        expectedValue = yes(if (generateWelshPDF) Some("Ydw") else None),
        generateWelshPDF = generateWelshPDF
      )
    )

    behave.like(pdfField(fieldName = "IHT435_17", expectedValue = "88728", generateWelshPDF = generateWelshPDF))

    behave.like(
      pdfField(
        fieldName = "IHT435_18",
        expectedValue = no(if (generateWelshPDF) Some("Nac ydw") else None),
        generateWelshPDF = generateWelshPDF
      )
    )

    describeTest("IHT435_20", isWelshTest = generateWelshPDF) in
      withAcroForm(generateWelshPDF = generateWelshPDF) { acroForm =>
        checkMultipleFieldValues(
          acroForm = acroForm,
          baseFieldName = "IHT435_20",
          expectedDate = "13052017",
          totalFields = noDigitsInDate
        )
      }
  }

  private def pdfFieldTestPart3(generateWelshPDF: Boolean): Unit = {
    behave.like(pdfField(fieldName = "IHT435_21", expectedValue = "888", generateWelshPDF = generateWelshPDF))
    behave.like(
      pdfField(
        fieldName = "IHT435_22",
        expectedValue = yes(if (generateWelshPDF) Some("Oes") else None),
        generateWelshPDF = generateWelshPDF
      )
    )
    behave.like(
      pdfField(
        fieldName = "IHT435_23",
        expectedValue = no(if (generateWelshPDF) Some("Nac ydy") else None),
        generateWelshPDF = generateWelshPDF
      )
    )
    behave.like(pdfField(fieldName = "IHT435_24", "777", generateWelshPDF = generateWelshPDF))
    behave.like(
      pdfField(
        fieldName = "IHT435_26",
        expectedValue = yes(if (generateWelshPDF) Some("Byddai") else None),
        generateWelshPDF = generateWelshPDF
      )
    )
    behave.like(pdfField(fieldName = "IHT435_27", expectedValue = "3333", generateWelshPDF = generateWelshPDF))
    behave.like(pdfField(fieldName = "IHT435_28", expectedValue = "229988", generateWelshPDF = generateWelshPDF))

    describeTest("IHT435_10_1 to 7 when field in cache but it can be calculated", isWelshTest = generateWelshPDF) in {
      val cacheMap: CacheMap = new CacheMap(
        cacheMapKey,
        Map[String, JsValue](
          Constants.percentagePassedToDirectDescendantsId -> JsString("34.8899"),
          Constants.propertyInEstateId                    -> JsBoolean(true),
          Constants.propertyPassingToDirectDescendantsId  -> JsString(Constants.all)
        )
      )
      withAcroForm(filledCacheMap = cacheMap, generateWelshPDF = generateWelshPDF) { acroForm =>
        checkMultipleFieldValues(
          acroForm = acroForm,
          baseFieldName = "IHT435_10",
          expectedDate = "100    ",
          totalFields = noDigitsInDecimal
        )
      }

    }

    describeTest("IHT435_26", isWelshTest = generateWelshPDF) + " when field in cache but it can be calculated" in {
      val cacheMap = CacheMap(
        cacheMapKey,
        Map(
          Constants.transferAvailableWhenPropertyChangedId -> JsBoolean(true),
          Constants.claimDownsizingThresholdId             -> JsBoolean(true),
          Constants.transferAnyUnusedThresholdId           -> JsBoolean(true),
          Constants.datePropertyWasChangedId               -> JsString("2017-04-05")
        )
      )
      withAcroForm(filledCacheMap = cacheMap, generateWelshPDF = generateWelshPDF) { acroForm =>
        acroForm.getField("IHT435_26").getValueAsString mustBe no(if (generateWelshPDF) Some("Na fyddai") else None)
      }
    }
  }

  private def pdfFieldTest(generateWelshPDF: Boolean): Unit = {
    pdfFieldTestPart1(generateWelshPDF = generateWelshPDF)
    pdfFieldTestPart2(generateWelshPDF = generateWelshPDF)
    pdfFieldTestPart3(generateWelshPDF = generateWelshPDF)
  }

  "PDFHelper" must {
    behave.like(pdfFieldTest(generateWelshPDF = false))

    behave.like(pdfFieldTest(generateWelshPDF = true))
  }

}
