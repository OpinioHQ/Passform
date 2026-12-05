package com.opinio.passform.service;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.core.io.InputStreamSource;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;

import com.opinio.passform.domain.attachment.Attachment;
import com.opinio.passform.domain.attachment.FileTypes;
import com.opinio.passform.domain.attachment.FileTypes.Audience;
import com.opinio.passform.domain.error.DomainException;
import com.opinio.passform.domain.error.ErrorCode;
import com.opinio.passform.service.AttachmentTransactions.CopyPlan;
import com.opinio.passform.service.FormService.CreatedForm;
import com.opinio.passform.storage.FileStorage;

// 폼 설명란·문항 첨부(SPEC 5절 131~134행, 180~181행, 207~208행, AC63).
// 여기에는 @Transactional을 두지 않는다. S3를 부르는 동안 DB 연결과 폼·사용자 행 잠금을 쥐지 않기 위해서다.
@Service
public class AttachmentService {

	private final AttachmentTransactions transactions;

	private final FormService forms;

	private final FileStorage storage;

	private final FileCleanup cleanup;

	private TrialRules trialRules = TrialRules.NONE;

	public AttachmentService(AttachmentTransactions transactions, FormService forms, FileStorage storage, FileCleanup cleanup) {
		this.transactions = transactions;
		this.forms = forms;
		this.storage = storage;
		this.cleanup = cleanup;
	}

	// 로그인 없는 체험(SPEC 4절, AC96). 주입되지 않는 시험 문맥에서는 NONE이다.
	@Autowired(required = false)
	public void setTrialRules(TrialRules trialRules) {
		this.trialRules = trialRules;
	}

	// 체험 사용자는 파일을 올릴 수 없다(SPEC 4절, AC96).
	public UploadedAttachment add(AddCommand command) {
		trialRules.requireNoUploads(command.userId());
		UUID formId = FormService.parseId(command.formId());
		long used = transactions.checkBeforeUpload(command);
		String filename = FileTypes.cleanFilename(command.filename());
		String contentType = FileTypes.detect(filename, headOf(command.content()), Audience.CREATOR);
		if (used + command.sizeBytes() > StorageQuotaService.LIMIT_BYTES) {
			throw new DomainException(ErrorCode.STORAGE_QUOTA_EXCEEDED);
		}

		// 키는 서버가 새로 만들고 파일 이름을 넣지 않는다.
		String key = "attachments/" + formId + "/" + UUID.randomUUID();
		try {
			storage.put(key, command.content(), command.sizeBytes(), contentType);
			return transactions.saveUploaded(command, filename, contentType, key);
		}
		catch (RuntimeException exception) {
			// S3가 저장한 뒤 응답이 끊겨 put이 실패할 수 있고, 커밋 실패도 여기로 온다. 실패한 요청의 원본을 남기지 않는다.
			cleanup.deleteNow(formId, key);
			throw exception;
		}
	}

	public void remove(RemoveCommand command) {
		transactions.remove(command);
	}

	// 폼 복사(AC40, SPEC 5절 128행). 첨부 원본도 새 키로 복사해 원본 폼을 지워도 복사본이 남게 한다(사람 결정, #63).
	public CreatedForm copyForm(UUID userId, String formId) {
		CopyPlan plan = transactions.planCopy(userId, formId);
		long total = plan.files().stream().mapToLong(Attachment::getSizeBytes).sum();
		if (total > 0 && plan.usedBytes() + total > StorageQuotaService.LIMIT_BYTES) {
			throw new DomainException(ErrorCode.STORAGE_QUOTA_EXCEEDED);
		}
		List<CopiedFile> copied = new ArrayList<>();
		try {
			for (Attachment file : plan.files()) {
				String key = "attachments/" + plan.sourceFormId() + "/" + UUID.randomUUID();
				// 복사가 예외로 끝나도 대상이 생겼을 수 있어 먼저 목록에 넣는다.
				copied.add(new CopiedFile(file.getId().toString(), file.getQuestionId(), file.getFilename(),
						file.getContentType(), file.getSizeBytes(), key));
				storage.copy(file.getS3Key(), key);
			}
			return forms.copy(userId, formId, copied);
		}
		catch (RuntimeException exception) {
			copied.forEach(file -> cleanup.deleteNow(plan.sourceFormId(), file.key()));
			throw exception;
		}
	}

	// 권한을 확인한 뒤에만 Presigned URL을 만든다.
	public URI downloadUrl(DownloadCommand command) {
		Attachment attachment = transactions.readableAttachment(command);
		return storage.presignDownload(attachment.getS3Key(), attachment.getContentType(), attachment.getFilename(),
				FileTypes.opensInline(attachment.getContentType()));
	}

	private static byte[] headOf(InputStreamSource content) {
		try (InputStream stream = content.getInputStream()) {
			return stream.readNBytes(FileTypes.HEAD_BYTES);
		}
		catch (IOException exception) {
			throw new UncheckedIOException(exception);
		}
	}

	public record AddCommand(UUID userId, String formId, String questionId, String filename, long sizeBytes,
			InputStreamSource content) {
	}

	public record RemoveCommand(UUID userId, String formId, String questionId, String attachmentId) {
	}

	public record DownloadCommand(Optional<UUID> userId, String formId, String questionId, String attachmentId) {
	}

	public record UploadedAttachment(UUID attachmentId, String filename, String contentType, long sizeBytes) {
	}

}
