package cc.kate0115.solilo.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import cc.kate0115.solilo.R
import cc.kate0115.solilo.data.ApiEndpoints
import cc.kate0115.solilo.ui.components.SoliloPrimaryButton
import cc.kate0115.solilo.ui.theme.LocalSoliloColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AuthScreen(
  apiBaseUrl: String,
  authBusy: Boolean,
  authError: String?,
  onSubmitAuth: (email: String, password: String, isSignUp: Boolean) -> Unit,
  onUpdateApiBaseUrl: (String) -> Unit,
  onEnterSandbox: () -> Unit,
) {
  var isSignUp by rememberSaveable { mutableStateOf(false) }
  var email by rememberSaveable { mutableStateOf("") }
  var password by rememberSaveable { mutableStateOf("") }
  var showPassword by rememberSaveable { mutableStateOf(false) }
  var showServerConfig by rememberSaveable { mutableStateOf(false) }
  var serverDraft by rememberSaveable(apiBaseUrl) { mutableStateOf(apiBaseUrl) }

  val focusManager = LocalFocusManager.current
  val soliloColors = LocalSoliloColors.current

  Box(
    modifier = Modifier
      .fillMaxSize()
      .systemBarsPadding()
      .imePadding()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 20.dp, vertical = 28.dp),
    contentAlignment = Alignment.Center,
  ) {
    Card(
      modifier = Modifier
        .fillMaxWidth()
        .widthIn(max = 440.dp),
      shape = RoundedCornerShape(18.dp),
      border = BorderStroke(1.dp, soliloColors.border),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
      Column(
        modifier = Modifier.padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Image(
            painter = painterResource(id = R.drawable.solilo_app_icon),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
              .size(48.dp)
              .clip(RoundedCornerShape(12.dp))
              .border(1.dp, soliloColors.border, RoundedCornerShape(12.dp)),
          )
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
              text = "Solilo",
              style = MaterialTheme.typography.headlineSmall,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = "独自一人的时间线，喃喃自语，或顺手吹向联邦宇宙的风里。",
              style = MaterialTheme.typography.bodyMedium,
              color = soliloColors.muted,
            )
          }
        }

        Text(
          text = "与 Web 端共用同一套 Firebase 邮箱与密码，登录后自动同步你的过往时间线与联邦账号。",
          style = MaterialTheme.typography.bodySmall,
          color = soliloColors.muted,
        )

        OutlinedTextField(
          value = email,
          onValueChange = { email = it },
          modifier = Modifier.fillMaxWidth(),
          label = { Text("邮箱") },
          placeholder = { Text("you@kate0115.cc") },
          singleLine = true,
          shape = RoundedCornerShape(12.dp),
          keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Email,
            imeAction = ImeAction.Next,
          ),
          keyboardActions = KeyboardActions(
            onNext = { focusManager.moveFocus(FocusDirection.Down) },
          ),
        )

        OutlinedTextField(
          value = password,
          onValueChange = { password = it },
          modifier = Modifier.fillMaxWidth(),
          label = { Text("密码") },
          supportingText = { Text("至少 6 位字符，与 Web 端账号互通") },
          singleLine = true,
          shape = RoundedCornerShape(12.dp),
          visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
          trailingIcon = {
            TextButton(onClick = { showPassword = !showPassword }) {
              Text(if (showPassword) "隐藏" else "显示")
            }
          },
          keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            imeAction = ImeAction.Done,
          ),
          keyboardActions = KeyboardActions(
            onDone = {
              focusManager.clearFocus()
              onSubmitAuth(email, password, isSignUp)
            },
          ),
        )

        if (!authError.isNullOrBlank()) {
          Text(
            text = authError,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
          )
        }

        SoliloPrimaryButton(
          onClick = { onSubmitAuth(email, password, isSignUp) },
          modifier = Modifier.fillMaxWidth(),
          enabled = !authBusy,
        ) {
          Text(
            text = when {
              authBusy -> "正在处理…"
              isSignUp -> "创建个人账号"
              else -> "登录时间线"
            },
            fontWeight = FontWeight.SemiBold,
          )
        }

        HorizontalDivider(color = soliloColors.border)

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          TextButton(onClick = { isSignUp = !isSignUp }) {
            Text(if (isSignUp) "已有账号？直接登录" else "还没有账号？创建一个")
          }
          TextButton(onClick = onEnterSandbox) {
            Text("进入本地预览")
          }
        }

        TextButton(
          onClick = { showServerConfig = !showServerConfig },
          modifier = Modifier.align(Alignment.Start),
        ) {
          Text(
            text = if (showServerConfig) "收起后端地址设置 ▴" else "后端地址：$apiBaseUrl ▾",
            style = MaterialTheme.typography.labelMedium,
            color = soliloColors.muted,
          )
        }

        if (showServerConfig) {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              FilterChip(
                selected = serverDraft == ApiEndpoints.EMULATOR_LOCAL_API,
                onClick = {
                  serverDraft = ApiEndpoints.EMULATOR_LOCAL_API
                  onUpdateApiBaseUrl(ApiEndpoints.EMULATOR_LOCAL_API)
                },
                label = { Text("模拟器本地后端") },
              )
              FilterChip(
                selected = serverDraft == ApiEndpoints.PRODUCTION_API,
                onClick = {
                  serverDraft = ApiEndpoints.PRODUCTION_API
                  onUpdateApiBaseUrl(ApiEndpoints.PRODUCTION_API)
                },
                label = { Text("线上 kate0115.cc") },
              )
            }
            Row(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              OutlinedTextField(
                value = serverDraft,
                onValueChange = { serverDraft = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                label = { Text("自定义 API 地址") },
                shape = RoundedCornerShape(10.dp),
              )
              OutlinedButton(
                onClick = { onUpdateApiBaseUrl(serverDraft) },
                modifier = Modifier.height(52.dp),
              ) {
                Text("保存")
              }
            }
          }
        }
      }
    }
    Spacer(modifier = Modifier.height(12.dp))
  }
}
